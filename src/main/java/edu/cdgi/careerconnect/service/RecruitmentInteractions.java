package edu.cdgi.careerconnect.service;

import edu.cdgi.careerconnect.dto.RecruitmentApi.*;
import edu.cdgi.careerconnect.dto.StudentApi.Notice;
import edu.cdgi.careerconnect.entity.Types.Stage;
import edu.cdgi.careerconnect.dto.Api.StageEdit;
import edu.cdgi.careerconnect.repository.RecruitmentRepository;
import java.net.URI;
import java.time.*;
import java.sql.Timestamp;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static edu.cdgi.careerconnect.exception.ApiException.*;
import static edu.cdgi.careerconnect.repository.RecruitmentRepository.number;

@Service
@Transactional
public class RecruitmentInteractions {
    private final RecruitmentRepository data;
    private final Placement placement;
    private final Clock clock;

    public RecruitmentInteractions(RecruitmentRepository data, Placement placement, Clock clock) {
        this.data = data;
        this.placement = placement;
        this.clock = clock;
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> interviews(String email, boolean recruiter) {
        String name = recruiter ? "s.name" : "r.company_name";
        String filter = recruiter ? "r.account_id" : "st.account_id";
        return data.list("""
            SELECT i.id, i.application_id, i.mode, i.venue, i.cancelled, j.title AS job_title,
                   DATE_FORMAT(i.starts_at, '%Y-%m-%dT%H:%i:%sZ') AS starts_at,
                   DATE_FORMAT(i.updated_at, '%Y-%m-%dT%H:%i:%s.%fZ') AS updated_at,
            """ + " " + name + " AS contact " + """
            FROM recruiter_interviews i JOIN job_applications a ON a.id=i.application_id
            JOIN jobs j ON j.id=a.job_id JOIN recruiters r ON r.id=j.recruiter_id
            JOIN students st ON st.id=a.student_id JOIN accounts s ON s.id=st.account_id
            JOIN accounts actor ON actor.id=
            """ + " " + filter + " WHERE actor.email=? ORDER BY i.cancelled, i.starts_at", email);
    }

    public void schedule(String email, long id, InterviewEdit edit) {
        var application = data.application(email, true, id);
        if (!edit.startsAt().isAfter(clock.instant())) throw bad("Choose a future interview time.");
        if (List.of("SELECTED", "REJECTED").contains(application.get("stage"))) {
            throw conflict("Move this application to an active stage first.");
        }
        if (edit.mode() == InterviewMode.ONLINE) requireMeetingLink(edit.venue());
        data.write("""
            INSERT INTO recruiter_interviews (application_id,starts_at,mode,venue,updated_at)
            VALUES (?,?,?,?,UTC_TIMESTAMP(6)) AS incoming
            ON DUPLICATE KEY UPDATE starts_at=incoming.starts_at, mode=incoming.mode,
              venue=incoming.venue,cancelled=FALSE,updated_at=UTC_TIMESTAMP(6)
            """, id, utc(edit.startsAt()), edit.mode().name(), edit.venue().strip());
        placement.updateApplication(email, id, new StageEdit(Stage.INTERVIEW_SCHEDULED));
        send(email, true, id, "Interview scheduled or rescheduled for " + edit.startsAt().atZone(clock.getZone())
            + ". See Interview Schedule for joining details.");
    }

    public void cancel(String email, long id) {
        var application = data.application(email, true, id);
        if (data.write("""
            UPDATE recruiter_interviews SET cancelled=TRUE,updated_at=UTC_TIMESTAMP(6)
            WHERE application_id=? AND cancelled=FALSE
            """, id) == 0) throw missing("Active interview not found.");
        if ("INTERVIEW_SCHEDULED".equals(application.get("stage"))) {
            placement.updateApplication(email, id, new StageEdit(Stage.SHORTLISTED));
        }
        send(email, true, id, "The interview has been cancelled.");
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> threads(String email, boolean recruiter) {
        String owner = recruiter ? "r.account_id" : "st.account_id";
        String name = recruiter ? "person.name" : "r.company_name";
        return data.list("""
            SELECT a.id, j.title, m.body AS latest,
                   DATE_FORMAT(m.created_at,'%Y-%m-%dT%H:%i:%sZ') AS updated_at,
                   (SELECT COUNT(*) FROM application_messages unread
                    WHERE unread.application_id=a.id AND unread.sender=? AND unread.read_at IS NULL) AS unread,
            """ + " " + name + " AS contact " + """
            FROM job_applications a JOIN jobs j ON j.id=a.job_id JOIN recruiters r ON r.id=j.recruiter_id
            JOIN students st ON st.id=a.student_id JOIN accounts person ON person.id=st.account_id
            JOIN accounts actor ON actor.id=
            """ + " " + owner + " " + """
            LEFT JOIN application_messages m ON m.id=(SELECT MAX(last.id) FROM application_messages last WHERE last.application_id=a.id)
            WHERE actor.email=? ORDER BY m.id DESC, a.created_at DESC
            """, other(recruiter), email);
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> messages(String email, boolean recruiter, long applicationId) {
        data.application(email, recruiter, applicationId);
        return data.list("""
            SELECT id, sender, body, DATE_FORMAT(created_at,'%Y-%m-%dT%H:%i:%sZ') AS created_at, read_at IS NOT NULL AS read_message
            FROM application_messages WHERE application_id=? ORDER BY id
            """, applicationId);
    }

    public void markRead(String email, boolean recruiter, long applicationId) {
        data.application(email, recruiter, applicationId);
        data.write("UPDATE application_messages SET read_at=UTC_TIMESTAMP(6) WHERE application_id=? AND sender=? AND read_at IS NULL",
            applicationId, other(recruiter));
    }

    public void send(String email, boolean recruiter, long applicationId, String body) {
        data.application(email, recruiter, applicationId);
        data.write("""
            INSERT INTO application_messages (application_id,sender,body,created_at)
            VALUES (?,?,?,UTC_TIMESTAMP(6))
            """, applicationId, recruiter ? "RECRUITER" : "STUDENT", body.strip());
    }

    public List<Notice> communicationNotices(String email, boolean recruiter) {
        List<Notice> notices = new ArrayList<>();
        for (var thread : threads(email, recruiter)) {
            if (number(thread, "unread") > 0) {
                notices.add(new Notice("MSG:" + thread.get("id") + ":" + thread.get("updated_at"),
                    "Unread application messages", thread.get("contact") + " · " + thread.get("title"), true));
            }
        }
        for (var interview : interviews(email, recruiter)) {
            Instant start = Instant.parse((String) interview.get("starts_at"));
            if (start.isBefore(clock.instant().minus(Duration.ofDays(1)))) continue;
            if (!recruiter || start.isBefore(clock.instant().plus(Duration.ofDays(2)))) {
                String title = Boolean.TRUE.equals(interview.get("cancelled")) ? "Interview cancelled" : "Interview schedule";
                notices.add(new Notice("INT:" + interview.get("id") + ":" + interview.get("updated_at"),
                    title, interview.get("job_title") + " · " + interview.get("contact"), true));
            }
        }
        return notices;
    }

    private static String other(boolean recruiter) { return recruiter ? "STUDENT" : "RECRUITER"; }

    private static Timestamp utc(Instant time) {
        return Timestamp.valueOf(LocalDateTime.ofInstant(time, ZoneOffset.UTC));
    }

    private static void requireMeetingLink(String value) {
        try {
            URI uri = URI.create(value.strip());
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) {
                throw bad("Enter a valid HTTPS meeting link.");
            }
        } catch (IllegalArgumentException exception) {
            throw bad("Enter a valid HTTPS meeting link.");
        }
    }
}
