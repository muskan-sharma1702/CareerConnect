package edu.cdgi.careerconnect.controller;

import edu.cdgi.careerconnect.repository.RecruitmentRepository;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PublicSiteController {
    private final RecruitmentRepository data;
    private final Clock clock;
    private final String supportPhone;

    public PublicSiteController(RecruitmentRepository data, Clock clock,
                                @Value("${careerconnect.public.support-phone:}") String supportPhone) {
        this.data = data;
        this.clock = clock;
        this.supportPhone = supportPhone.strip();
    }

    public record Summary(long openJobs, long verifiedEmployers, long employmentTypes) {}
    public record Contact(String email, String phone) {}

    @GetMapping("/api/public/site-summary")
    Summary summary() {
        var jobs = data.one("""
            SELECT COUNT(*) AS opportunities, COUNT(DISTINCT j.employment) AS types
            FROM jobs j JOIN recruiters r ON r.id=j.recruiter_id JOIN accounts a ON a.id=r.account_id
            WHERE a.enabled AND j.approval='APPROVED' AND NOT j.closed AND j.deadline>=? AND EXISTS (
                SELECT 1 FROM recruiter_verifications v WHERE v.recruiter_id=r.id AND v.status='VERIFIED'
                  AND v.company_name=r.company_name)
            """, LocalDate.now(clock));
        var employers = data.one("""
            SELECT COUNT(*) AS employers FROM recruiters r JOIN accounts a ON a.id=r.account_id
            WHERE a.enabled AND EXISTS (SELECT 1 FROM recruiter_verifications v WHERE v.recruiter_id=r.id
              AND v.status='VERIFIED' AND BINARY v.company_name=BINARY r.company_name)
            """);
        return new Summary(RecruitmentRepository.number(jobs,"opportunities"),
            RecruitmentRepository.number(employers,"employers"), RecruitmentRepository.number(jobs,"types"));
    }

    @GetMapping("/api/public/contact")
    Contact contact() {
        var setting = data.one("SELECT support_email FROM admin_platform_settings WHERE id=1");
        String email = setting.get("support_email") instanceof String address &&
            address.matches("[^@\\s]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}") ? address : null;
        String phone = supportPhone.matches("\\+?[0-9 ()-]{7,31}") ? supportPhone : null;
        return new Contact(email,phone);
    }
}
