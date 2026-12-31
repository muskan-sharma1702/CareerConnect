package edu.cdgi.careerconnect.controller;

import edu.cdgi.careerconnect.dto.Api.ProfileItemView;
import edu.cdgi.careerconnect.dto.StudentApi.*;
import edu.cdgi.careerconnect.entity.StudentDocument;
import edu.cdgi.careerconnect.service.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/student")
public class StudentWorkspaceController {
    private final Profiles profiles;
    private final StudentPortfolio portfolio;
    private final StudentDashboard dashboard;
    private final Accounts accounts;
    private final EmailVerification verification;

    public StudentWorkspaceController(Profiles profiles, StudentPortfolio portfolio, StudentDashboard dashboard,
                                      Accounts accounts, EmailVerification verification) {
        this.profiles = profiles;
        this.portfolio = portfolio;
        this.dashboard = dashboard;
        this.accounts = accounts;
        this.verification = verification;
    }

    @GetMapping("/dashboard")
    Dashboard dashboard(Principal principal) {
        return dashboard.load(principal.getName());
    }

    @PostMapping("/notifications/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void markRead(Principal principal) {
        dashboard.markRead(principal.getName());
    }

    @PutMapping("/portfolio/details")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void details(Principal principal, @Valid @RequestBody DetailsEdit body) {
        portfolio.saveDetails(id(principal), body);
    }

    @PostMapping("/portfolio/photo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void photo(Principal principal, @RequestParam MultipartFile file) {
        portfolio.upload(id(principal), StudentPortfolio.PHOTO, null, file);
    }

    @GetMapping("/portfolio/photo")
    ResponseEntity<byte[]> photo(Principal principal) {
        return response(portfolio.download(id(principal), StudentPortfolio.PHOTO), true);
    }

    @PostMapping("/portfolio/resume")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resume(Principal principal, @RequestParam MultipartFile file) {
        portfolio.upload(id(principal), StudentPortfolio.RESUME, null, file);
    }

    @GetMapping("/portfolio/resume")
    ResponseEntity<byte[]> resume(Principal principal) {
        return response(portfolio.download(id(principal), StudentPortfolio.RESUME), false);
    }

    @GetMapping("/portfolio/resume/ats")
    AtsCheck ats(Principal principal) {
        return portfolio.analyze(id(principal));
    }

    @PostMapping("/portfolio/certificates")
    @ResponseStatus(HttpStatus.CREATED)
    ProfileItemView createCertificate(Principal principal, @Valid @ModelAttribute CertificateEdit body) {
        return profiles.saveCertificate(principal.getName(), null, body);
    }

    @PostMapping("/portfolio/certificates/{id}")
    ProfileItemView updateCertificate(Principal principal, @PathVariable long id, @Valid @ModelAttribute CertificateEdit body) {
        return profiles.saveCertificate(principal.getName(), id, body);
    }

    @GetMapping("/portfolio/certificates/{id}/file")
    ResponseEntity<byte[]> certificate(Principal principal, @PathVariable long id) {
        return response(portfolio.download(id(principal), StudentPortfolio.certificateSlot(id)), false);
    }

    @PostMapping("/account/email/otp")
    Map<String, String> emailOtp(@Valid @RequestBody EmailAddress body, HttpServletRequest request) {
        return verification.issue(request, EmailVerification.Purpose.EMAIL_CHANGE, body.email());
    }

    @PutMapping("/account/email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeEmail(Principal principal, @Valid @RequestBody EmailChange body, HttpServletRequest request) {
        verification.verify(request, EmailVerification.Purpose.EMAIL_CHANGE, body.email(), body.code());
        accounts.changeEmail(principal.getName(), body.email(), body.currentPassword());
        request.getSession().invalidate();
    }

    @DeleteMapping("/account")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteAccount(Principal principal, @Valid @RequestBody DeleteAccount body, HttpServletRequest request) {
        accounts.deleteStudent(principal.getName(), body.currentPassword(), body.confirmation());
        request.getSession().invalidate();
    }

    private long id(Principal principal) {
        return profiles.studentId(principal.getName());
    }

    private ResponseEntity<byte[]> response(StudentDocument document, boolean inline) {
        var disposition = inline ? ContentDisposition.inline() : ContentDisposition.attachment();
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(document.mediaType))
            .header(HttpHeaders.CONTENT_DISPOSITION, disposition.filename(document.filename, StandardCharsets.UTF_8).build().toString())
            .body(document.content);
    }
}
