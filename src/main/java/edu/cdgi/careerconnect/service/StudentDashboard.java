package edu.cdgi.careerconnect.service;

import edu.cdgi.careerconnect.dto.Api.*;
import edu.cdgi.careerconnect.dto.StudentApi.*;
import edu.cdgi.careerconnect.entity.Job;
import edu.cdgi.careerconnect.entity.Student;
import edu.cdgi.careerconnect.entity.Types.*;
import edu.cdgi.careerconnect.repository.JobRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudentDashboard {
    private static final long DEADLINE_WINDOW = 14;
    private final Profiles profiles;
    private final Placement placement;
    private final JobRepository jobs;
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final RecruitmentInteractions interactions;

    public StudentDashboard(Profiles profiles, Placement placement, JobRepository jobs, JdbcTemplate jdbc, Clock clock,
                            RecruitmentInteractions interactions) {
        this.profiles = profiles;
        this.placement = placement;
        this.jobs = jobs;
        this.jdbc = jdbc;
        this.clock = clock;
        this.interactions = interactions;
    }

    @Transactional(readOnly=true)
    public Dashboard load(String email) {
        return build(email);
    }

    @Transactional
    public void markRead(String email) {
        Student student = profiles.student(email);
        for (Notice notice : build(email).notices()) {
            if (notice.unread()) {
                jdbc.update("""
                    INSERT IGNORE INTO student_notification_reads (student_id, notification_key)
                    VALUES (?, ?)
                    """, student.id, notice.key());
            }
        }
    }

    private Dashboard build(String email) {
        Student student = profiles.student(email);
        StudentView profile = profiles.view(student);
        LocalDate today = LocalDate.now(clock);
        var applications = placement.studentApplications(email);
        var applied = new HashSet<Long>();
        var counts = new EnumMap<Stage, Long>(Stage.class);
        for (Stage stage : Stage.values()) counts.put(stage, 0L);
        for (ApplicationView application : applications) {
            applied.add(application.jobId());
            counts.merge(application.stage(), 1L, Long::sum);
        }
        List<Opportunity> opportunities = jobs.findByApprovalAndClosedFalseAndDeadlineGreaterThanEqualOrderByDeadlineAscIdAsc(
            Approval.APPROVED, today).stream().filter(job -> !applied.contains(job.id))
            .map(job -> opportunity(profile, job, today)).toList();
        var recommendations = opportunities.stream()
            .sorted(Comparator.comparingInt((Opportunity job) -> job.matches().size()).reversed()
                .thenComparing(Opportunity::deadline).thenComparingLong(Opportunity::id)).limit(4).toList();
        var deadlines = opportunities.stream().filter(job -> job.daysLeft() <= DEADLINE_WINDOW).limit(5).toList();
        var notices = notices(email, student.id, profile.portfolio(), applications, deadlines);
        return new Dashboard(profile.portfolio(), counts, applications.stream().limit(5).toList(), recommendations, deadlines, notices);
    }

    private List<Notice> notices(String email, long studentId, Portfolio portfolio, List<ApplicationView> applications, List<Opportunity> deadlines) {
        Set<String> seen = new HashSet<>(jdbc.queryForList(
            "SELECT notification_key FROM student_notification_reads WHERE student_id = ?", String.class, studentId));
        List<Notice> notices = new ArrayList<>();
        interactions.communicationNotices(email, false).forEach(item ->
            notice(notices, seen, item.key(), item.title(), item.message()));
        jdbc.queryForList("""
            SELECT m.id,m.subject FROM admin_messages m JOIN accounts a ON a.id=m.recipient_id
            WHERE a.email=? AND m.read_at IS NULL ORDER BY m.id DESC LIMIT 10
            """,email).forEach(row -> notice(notices,seen,"AM:"+row.get("id"),"Administrative message",row.get("subject").toString()));
        applications.stream().filter(entry -> entry.stage() != Stage.APPLIED)
            .sorted(Comparator.comparing(ApplicationView::updatedAt).reversed()).limit(8)
            .forEach(entry -> notice(notices, seen, "APP:" + entry.id() + ":" + entry.updatedAt(),
                entry.jobTitle(), "Application status updated to " + stageName(entry.stage()) + "."));
        deadlines.stream().filter(job -> job.daysLeft() <= 7).forEach(job -> notice(notices, seen,
            "JOB:" + job.id() + ":" + job.deadline(), job.title(), job.daysLeft() == 0 ? "Applications close today." :
                "Application deadline in " + job.daysLeft() + (job.daysLeft() == 1 ? " day." : " days.")));
        if (!portfolio.missing().isEmpty()) notice(notices, seen, "PROFILE:" + portfolio.completion(),
            "Complete your profile", "Next step: " + portfolio.missing().getFirst() + ".");
        return notices;
    }

    private static void notice(List<Notice> notices, Set<String> seen, String key, String title, String body) {
        notices.add(new Notice(key, title, body, !seen.contains(key)));
    }

    private static String stageName(Stage stage) {
        return stage.name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    private static Opportunity opportunity(StudentView profile, Job job, LocalDate today) {
        var matches = new LinkedHashSet<String>();
        String requirements = job.skills + " " + job.description + " " + job.title;
        for (var skill : profile.skills()) {
            if (mentions(requirements, skill.title())) matches.add(skill.title());
        }
        if (mentions(job.qualification + " " + job.eligibility, profile.qualification()) ||
                profile.education().stream().anyMatch(item -> mentions(job.qualification + " " + job.eligibility, item.title()))) {
            matches.add("Education match");
        }
        String interests = profile.portfolio().interests();
        if (interests != null && Arrays.stream(interests.split("[,;\\n]"))
                .anyMatch(interest -> mentions(requirements, interest))) matches.add("Career interest");
        return new Opportunity(job.id, job.title, job.companyName, job.location, job.employment, job.deadline,
            ChronoUnit.DAYS.between(today, job.deadline), List.copyOf(matches));
    }

    private static boolean mentions(String content, String term) {
        if (term == null || term.strip().length() < 2) return false;
        return Pattern.compile("(?iu)(?<![\\p{L}\\p{N}])" + Pattern.quote(term.strip()) + "(?![\\p{L}\\p{N}])")
            .matcher(content).find();
    }
}
