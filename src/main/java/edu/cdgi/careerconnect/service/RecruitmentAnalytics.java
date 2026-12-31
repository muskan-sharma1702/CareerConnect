package edu.cdgi.careerconnect.service;

import edu.cdgi.careerconnect.dto.Api.StudentView;
import edu.cdgi.careerconnect.dto.RecruitmentApi.Source;
import edu.cdgi.careerconnect.entity.Types.Stage;
import edu.cdgi.careerconnect.repository.RecruitmentRepository;
import jakarta.servlet.http.HttpSession;
import java.time.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static edu.cdgi.careerconnect.repository.RecruitmentRepository.number;

@Service
public class RecruitmentAnalytics {
    private static final Pattern EXPERIENCE = Pattern.compile("\\b(internship|intern|work experience|professional experience|experience)\\b", Pattern.CASE_INSENSITIVE);
    private final RecruitmentRepository data;
    private final Placement placement;
    private final StudentPortfolio portfolio;
    private final Clock clock;

    public RecruitmentAnalytics(RecruitmentRepository data, Placement placement, StudentPortfolio portfolio, Clock clock) {
        this.data = data;
        this.placement = placement;
        this.portfolio = portfolio;
        this.clock = clock;
    }

    public void recordView(long id, HttpSession session) {
        String key = "view:" + id % 256;
        String impression = id + ":" + LocalDate.now(clock);
        synchronized (session) {
            if (impression.equals(session.getAttribute(key))) return;
            data.write("""
                INSERT INTO recruiter_job_views (job_id,observed_on) VALUES (?,?)
                ON DUPLICATE KEY UPDATE views=views+1
                """, id, LocalDate.now(clock));
            session.setAttribute(key, impression);
        }
    }

    public void recordSource(long application, Source source) {
        data.write("INSERT INTO application_referrals (application_id,source) VALUES (?,?)", application, source.name());
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> candidates(String email) {
        long owner = data.owner(email);
        var entries = data.list("""
            SELECT a.id, a.student_id, j.title AS job_title, j.id AS job_id,
                   j.skills, j.qualification, j.eligibility, a.stage,
                   DATE_FORMAT(a.created_at,'%Y-%m-%dT%H:%i:%sZ') AS applied_at,
                   COALESCE(ref.source,'UNKNOWN') AS source
            FROM job_applications a JOIN jobs j ON j.id=a.job_id
            LEFT JOIN application_referrals ref ON ref.application_id=a.id
            WHERE j.recruiter_id=? ORDER BY a.created_at DESC, a.id DESC
            """, owner);
        Map<Long, Integer> scores = new HashMap<>();
        Map<Long, StudentView> profiles = new HashMap<>();
        return entries.stream().map(entry -> {
            long student = number(entry, "student_id");
            StudentView profile = profiles.computeIfAbsent(student, ignored ->
                placement.applicantProfile(email, number(entry, "id")));
            Map<String,Object> row = new LinkedHashMap<>(entry);
            var info = profile.portfolio();
            var skills = profile.skills().stream().map(item -> item.title()).toList();
            var required = splitSkills((String) entry.get("skills"));
            var matched = required.stream().filter(term -> skills.stream().anyMatch(skill -> contains(skill, term))).toList();
            var missing = required.stream().filter(term -> !matched.contains(term)).toList();
            String qualification = (String) entry.get("qualification");
            boolean qualificationMatch = contains(profile.qualification(), qualification) ||
                profile.education().stream().anyMatch(item -> contains(item.title(), qualification));
            boolean experienceRequired = EXPERIENCE.matcher((String) entry.get("eligibility")).find();
            int experience = experienceScore(info.experience());
            boolean experienceMatch = !experienceRequired || experience > 0;
            int skillPoints = required.isEmpty() ? 60 : Math.round(60f * matched.size() / required.size());
            int match = skillPoints + (qualificationMatch ? 25 : 0) + (experienceMatch ? 15 : 0);
            row.remove("student_id");
            row.remove("eligibility");
            row.put("name", profile.account().name());
            row.put("email", profile.account().email());
            row.put("phone", profile.phone());
            row.put("location", profile.location());
            row.put("skills", skills);
            row.put("qualification", profile.qualification());
            row.put("experience", info.experience());
            row.put("experienceRating", experience);
            row.put("strength", info.strength().percent());
            row.put("completion", info.completion());
            row.put("photo", info.photo());
            row.put("resume", info.resume());
            row.put("ats", info.resume() == null ? null : scores.computeIfAbsent(student, this::ats));
            row.put("match", match);
            row.put("qualified", match >= 70 && qualificationMatch);
            row.put("matched", matched);
            row.put("missing", missing);
            row.put("qualificationMatch", qualificationMatch);
            row.put("experienceRequired", experienceRequired);
            row.put("experienceMatch", experienceMatch);
            return row;
        }).toList();
    }

    private Integer ats(long student) {
        try { return portfolio.analyze(student).score(); }
        catch (ResponseStatusException invalid) { return null; }
    }

    @Transactional(readOnly=true)
    public Map<String,Object> dashboard(String email) {
        long owner = data.owner(email);
        var list = candidates(email);
        LocalDate today = LocalDate.now(clock);
        String weekStart = today.with(java.time.DayOfWeek.MONDAY).atStartOfDay(clock.getZone()).toInstant().toString();
        var jobs = data.list("""
            SELECT j.id,j.title,j.approval,j.closed,j.deadline,DATE_FORMAT(j.created_at,'%Y-%m-%dT%H:%i:%sZ') AS created_at,
                   (SELECT COUNT(*) FROM job_applications a WHERE a.job_id=j.id) AS applicants,
                   COALESCE((SELECT SUM(v.views) FROM recruiter_job_views v WHERE v.job_id=j.id),0) AS views
            FROM jobs j WHERE j.recruiter_id=? ORDER BY j.created_at DESC
            """, owner);
        for (var row : jobs) {
            LocalDate date = ((java.sql.Date) row.get("deadline")).toLocalDate();
            row.put("deadline", date.toString());
            row.put("availability", Boolean.TRUE.equals(row.get("closed")) ? "CLOSED" : date.isBefore(today) ? "EXPIRED" : "OPEN");
        }
        Map<String,Long> stages = new LinkedHashMap<>();
        for (Stage stage : Stage.values()) stages.put(stage.name(),
            list.stream().filter(row -> stage.name().equals(row.get("stage"))).count());
        Map<String,Long> stats = new LinkedHashMap<>();
        stats.put("Total postings", (long) jobs.size());
        stats.put("Active jobs", jobs.stream().filter(RecruitmentAnalytics::active).count());
        stats.put("Total applicants", (long) list.size());
        stats.put("Qualified candidates", list.stream().filter(row -> Boolean.TRUE.equals(row.get("qualified"))).count());
        stats.put("Pending approvals", jobs.stream().filter(row -> "PENDING".equals(row.get("approval"))).count());
        stats.put("Shortlisted", stages.get("SHORTLISTED"));
        stats.put("Selected", stages.get("SELECTED"));
        Map<String,Long> weekly = new LinkedHashMap<>();
        weekly.put("Total postings", jobs.stream().filter(row -> row.get("created_at").toString().compareTo(weekStart) >= 0).count());
        weekly.put("Active jobs", jobs.stream().filter(RecruitmentAnalytics::active)
            .filter(row -> row.get("created_at").toString().compareTo(weekStart) >= 0).count());
        weekly.put("Total applicants", list.stream().filter(row -> row.get("applied_at").toString().compareTo(weekStart) >= 0).count());
        weekly.put("Qualified candidates", list.stream().filter(row -> Boolean.TRUE.equals(row.get("qualified")))
            .filter(row -> row.get("applied_at").toString().compareTo(weekStart) >= 0).count());
        Map<String, Long> sourceCounts = counts(list, "source");
        var views = data.list("""
            SELECT v.observed_on AS day,SUM(v.views) AS count FROM recruiter_job_views v
            JOIN jobs j ON j.id=v.job_id WHERE j.recruiter_id=? GROUP BY v.observed_on ORDER BY v.observed_on
            """, owner);
        Map<String,Long> trend = list.stream().collect(Collectors.groupingBy(
            row -> Instant.parse(row.get("applied_at").toString()).atZone(clock.getZone()).toLocalDate().toString(),
            TreeMap::new, Collectors.counting()));
        return Map.of("stats", stats, "weekly", weekly, "stages", stages, "jobs", jobs, "recent", list.stream().limit(6).toList(),
            "sources", sourceCounts, "trend", trend, "views", views,
            "locations", list.stream().map(row -> Objects.toString(row.get("location"), "")).filter(place -> !place.isBlank()).toList());
    }

    private static boolean active(Map<String,Object> row) {
        return "OPEN".equals(row.get("availability")) && "APPROVED".equals(row.get("approval"));
    }

    private static Map<String,Long> counts(List<Map<String,Object>> rows, String key) {
        return rows.stream().collect(Collectors.groupingBy(row -> Objects.toString(row.get(key), "UNKNOWN"),
            LinkedHashMap::new, Collectors.counting()));
    }

    private static List<String> splitSkills(String value) {
        return Arrays.stream(value.split("[,;\\n|]")).map(String::strip).filter(term -> !term.isEmpty())
            .map(term -> term.toLowerCase(Locale.ROOT)).distinct().toList();
    }

    private static boolean contains(String text, String term) {
        if (text == null || term == null || term.isBlank()) return false;
        return Pattern.compile("(?iu)(?<![\\p{L}\\p{N}])" + Pattern.quote(term.strip()) + "(?![\\p{L}\\p{N}])")
            .matcher(text).find();
    }

    private static int experienceScore(String experience) {
        if (experience == null || experience.isBlank()) return 0;
        int score = 25;
        if (experience.split("\\s+").length >= 8) score += 25;
        if (Pattern.compile("\\b(?:built|led|developed|tested|managed|designed|supported|implemented)\\b",
                Pattern.CASE_INSENSITIVE).matcher(experience).find()) score += 25;
        if (Pattern.compile("\\b(?:19|20)\\d{2}\\b").matcher(experience).find()) score += 25;
        return score;
    }
}
