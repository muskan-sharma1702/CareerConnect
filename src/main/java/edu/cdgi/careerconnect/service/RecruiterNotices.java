package edu.cdgi.careerconnect.service;

import edu.cdgi.careerconnect.dto.StudentApi.Notice;
import edu.cdgi.careerconnect.repository.RecruitmentRepository;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecruiterNotices {
    private final RecruitmentRepository data;
    private final RecruitmentPublishing publishing;
    private final RecruitmentInteractions interactions;
    private final Accounts accounts;
    private final Clock clock;

    public RecruiterNotices(RecruitmentRepository data, RecruitmentPublishing publishing,
                            RecruitmentInteractions interactions, Accounts accounts, Clock clock) {
        this.data = data;
        this.publishing = publishing;
        this.interactions = interactions;
        this.accounts = accounts;
        this.clock = clock;
    }

    @Transactional(readOnly=true)
    public List<Notice> list(String email) {
        var records = new ArrayList<>(interactions.communicationNotices(email, true));
        long owner = data.owner(email);
        for (var job : data.list("""
            SELECT id,title,approval,deadline,closed,
                   DATE_FORMAT(updated_at,'%Y-%m-%dT%H:%i:%s.%fZ') AS changed
            FROM jobs WHERE recruiter_id=? ORDER BY updated_at DESC LIMIT 30
            """, owner)) {
            String title = job.get("title").toString();
            records.add(new Notice("JOB:" + job.get("id") + ":" + job.get("changed"), title, "Job approval: " + job.get("approval"), true));
            LocalDate deadline = LocalDate.parse(job.get("deadline").toString());
            LocalDate today = LocalDate.now(clock);
            if (!Boolean.TRUE.equals(job.get("closed")) && "APPROVED".equals(job.get("approval")) &&
                !deadline.isBefore(today) && !deadline.isAfter(today.plusDays(7))) {
                records.add(new Notice("DUE:" + job.get("id") + ":" + deadline, title, "Application deadline: " + deadline, true));
            }
        }
        for (var applicant : data.list("""
            SELECT a.id,j.title,person.name FROM job_applications a JOIN jobs j ON j.id=a.job_id
            JOIN students s ON s.id=a.student_id JOIN accounts person ON person.id=s.account_id
            WHERE j.recruiter_id=? ORDER BY a.created_at DESC LIMIT 20
            """, owner)) {
            records.add(new Notice("APP:" + applicant.get("id"), "New application", applicant.get("name") + " · " + applicant.get("title"), true));
        }
        for (var post : publishing.posts("recruiter", email).stream().limit(10).toList()) {
            records.add(new Notice("POST:" + post.get("id") + ":" + post.get("updated_at"),
                post.get("title").toString(), "Announcement status: " + post.get("approval"), true));
        }
        for (var payment : publishing.verifications(email).stream().limit(5).toList()) {
            records.add(new Notice("PAY:" + payment.get("id") + ":" + payment.get("updated_at"),
                "Company verification", "Status: " + payment.get("status"), true));
        }
        for(var update : data.list("""
            SELECT c.request_id,c.state,c.updated_at FROM verification_cases c
            JOIN recruiter_verifications v ON v.id=c.request_id WHERE v.recruiter_id=?
            ORDER BY c.updated_at DESC LIMIT 8
            """,owner)) {
            records.add(new Notice("CASE:"+update.get("request_id")+":"+update.get("updated_at"),
                "Verification review","Status: "+update.get("state"),true));
        }
        long account = accounts.current(email).id();
        for(var message : data.list("SELECT id,subject FROM admin_messages WHERE recipient_id=? AND read_at IS NULL ORDER BY id DESC LIMIT 10",account)) {
            records.add(new Notice("AM:"+message.get("id"),"Administrative message",message.get("subject").toString(),true));
        }
        var seen = new HashSet<>(data.list("SELECT notice_key FROM workspace_notification_reads WHERE account_id=?", account)
            .stream().map(row -> row.get("notice_key").toString()).toList());
        return records.stream().map(notice -> new Notice(notice.key(), notice.title(), notice.message(), !seen.contains(notice.key()))).toList();
    }

    @Transactional
    public void read(String email) {
        long account = accounts.current(email).id();
        for (Notice notice : list(email)) {
            if (notice.unread()) data.write("INSERT IGNORE INTO workspace_notification_reads (account_id,notice_key) VALUES (?,?)",
                account, notice.key());
        }
    }
}
