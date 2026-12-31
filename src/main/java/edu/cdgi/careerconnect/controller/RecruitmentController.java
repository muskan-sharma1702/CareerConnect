package edu.cdgi.careerconnect.controller;

import edu.cdgi.careerconnect.dto.RecruitmentApi.*;
import edu.cdgi.careerconnect.dto.StudentApi.*;
import edu.cdgi.careerconnect.service.*;
import edu.cdgi.careerconnect.repository.RecruitmentRepository;
import java.security.Principal;
import java.util.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/recruiter/workspace")
public class RecruitmentController {
    private final RecruitmentAnalytics analytics;
    private final RecruitmentPublishing publishing;
    private final RecruiterNotices notices;
    private final Accounts accounts;
    private final EmailVerification verification;
    private final StudentPortfolio portfolio;
    private final RecruitmentRepository data;

    public RecruitmentController(RecruitmentAnalytics analytics, RecruitmentPublishing publishing, RecruiterNotices notices,
            Accounts accounts, EmailVerification verification, StudentPortfolio portfolio, RecruitmentRepository data) {
        this.analytics = analytics;
        this.publishing = publishing;
        this.notices = notices;
        this.accounts = accounts;
        this.verification = verification;
        this.portfolio = portfolio;
        this.data = data;
    }

    @GetMapping
    Map<String,Object> overview(Principal user) {
        return analytics.dashboard(user.getName());
    }

    @GetMapping("/candidates")
    List<Map<String,Object>> candidates(Principal user) {
        return analytics.candidates(user.getName());
    }

    @GetMapping("/candidates/{id}/photo")
    ResponseEntity<byte[]> photo(Principal user, @PathVariable long id) {
        long student = RecruitmentRepository.number(data.application(user.getName(), true, id), "student_id");
        return file(portfolio.download(student, StudentPortfolio.PHOTO).content, MediaType.IMAGE_PNG, null);
    }

    @GetMapping("/candidates/{id}/resume")
    ResponseEntity<byte[]> resume(Principal user, @PathVariable long id) {
        long student = RecruitmentRepository.number(data.application(user.getName(), true, id), "student_id");
        var document = portfolio.download(student, StudentPortfolio.RESUME);
        return file(document.content, MediaType.parseMediaType(document.mediaType), document.filename);
    }

    @GetMapping("/candidates/{id}/ats")
    AtsCheck ats(Principal user, @PathVariable long id) {
        return portfolio.analyze(RecruitmentRepository.number(data.application(user.getName(), true, id), "student_id"));
    }

    @GetMapping("/identity")
    Map<String,Object> identity(Principal user) { return publishing.identity(user.getName()); }

    @GetMapping("/settings")
    Map<String,Object> settings(Principal user) { return publishing.settings(user.getName()); }

    @PutMapping("/settings") @ResponseStatus(HttpStatus.NO_CONTENT)
    void settings(Principal user, @Valid @RequestBody Settings body) { publishing.settings(user.getName(), body); }

    @PostMapping("/logo") @ResponseStatus(HttpStatus.NO_CONTENT)
    void logo(Principal user, @RequestParam MultipartFile file) { publishing.logo(user.getName(), file); }

    @GetMapping("/announcements")
    List<Map<String,Object>> posts(Principal user) { return publishing.posts("recruiter", user.getName()); }

    @PostMapping("/announcements") @ResponseStatus(HttpStatus.NO_CONTENT)
    void post(Principal user, @Valid @ModelAttribute PostEdit body) { publishing.savePost(user.getName(), null, body); }

    @PostMapping("/announcements/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void edit(Principal user, @PathVariable long id, @Valid @ModelAttribute PostEdit body) { publishing.savePost(user.getName(), id, body); }

    @DeleteMapping("/announcements/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void archive(Principal user, @PathVariable long id) { publishing.archive(user.getName(), id); }

    @GetMapping("/verification")
    List<Map<String,Object>> verification(Principal user) { return publishing.verifications(user.getName()); }

    @PostMapping("/verification") @ResponseStatus(HttpStatus.NO_CONTENT)
    void request(Principal user, @RequestParam MultipartFile file) { publishing.request(user.getName(), file); }

    @PostMapping("/verification/{id}/pay") @ResponseStatus(HttpStatus.NO_CONTENT)
    void pay(Principal user, @PathVariable long id) { publishing.pay(user.getName(), id); }

    @GetMapping("/verification/{id}/receipt")
    ResponseEntity<byte[]> receipt(Principal user, @PathVariable long id) {
        return file(publishing.receipt(user.getName(), id).getBytes(java.nio.charset.StandardCharsets.UTF_8),
            MediaType.TEXT_PLAIN, "careerconnect-demo-receipt.txt");
    }

    @GetMapping("/notifications")
    List<Notice> notices(Principal user) { return notices.list(user.getName()); }

    @PostMapping("/notifications/read") @ResponseStatus(HttpStatus.NO_CONTENT)
    void read(Principal user) { notices.read(user.getName()); }

    @GetMapping("/support")
    List<Map<String,Object>> support(Principal user) { return publishing.support(user.getName()); }

    @PostMapping("/support") @ResponseStatus(HttpStatus.NO_CONTENT)
    void support(Principal user, @Valid @RequestBody Problem body) { publishing.support(user.getName(), body); }

    @PostMapping("/email/otp")
    Map<String,String> emailOtp(@Valid @RequestBody EmailAddress body, HttpServletRequest request) {
        return verification.issue(request, EmailVerification.Purpose.RECRUITER_EMAIL_CHANGE, body.email());
    }

    @PutMapping("/email") @ResponseStatus(HttpStatus.NO_CONTENT)
    void email(Principal user, @Valid @RequestBody EmailChange body, HttpServletRequest request) {
        verification.verify(request, EmailVerification.Purpose.RECRUITER_EMAIL_CHANGE, body.email(), body.code());
        accounts.changeEmail(user.getName(), body.email(), body.currentPassword());
        request.getSession().invalidate();
    }

    @DeleteMapping("/account") @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(Principal user, @Valid @RequestBody DeleteAccount body, HttpServletRequest request) {
        accounts.deleteRecruiter(user.getName(), body.currentPassword(), body.confirmation());
        request.getSession().invalidate();
    }

    static ResponseEntity<byte[]> file(byte[] contents, MediaType type, String filename) {
        var response = ResponseEntity.ok().contentType(type);
        if (filename != null) {
            response.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                .filename(filename, java.nio.charset.StandardCharsets.UTF_8).build().toString());
        }
        return response.body(contents);
    }
}
