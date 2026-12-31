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
@RequestMapping("/api/admin/recruitment")
public class RecruitmentModerationController {
    private final RecruitmentPublishing publishing;
    private final AdminWorkspace workspace;
    public RecruitmentModerationController(RecruitmentPublishing publishing,AdminWorkspace workspace) {
        this.publishing = publishing;
        this.workspace = workspace;
    }

    @GetMapping("/announcements")
    List<Map<String,Object>> posts() { return publishing.posts("admin", null); }

    @GetMapping("/announcements/{id}/image")
    ResponseEntity<byte[]> image(@PathVariable long id) {
        return RecruitmentController.file(publishing.moderationImage(id), MediaType.IMAGE_PNG, null);
    }

    @PutMapping("/announcements/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void post(Principal actor,@PathVariable long id, @Valid @RequestBody Review body) {
        workspace.announcement(actor.getName(),id,body.decision(),body.note());
    }

    @GetMapping("/verification")
    List<Map<String,Object>> verifications() { return publishing.verifications(null); }

    @GetMapping("/verification/{id}/document")
    ResponseEntity<byte[]> document(@PathVariable long id) {
        return RecruitmentController.file(publishing.verificationDocument(id), MediaType.APPLICATION_PDF, "company-document.pdf");
    }

    @PutMapping("/verification/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void verification(@PathVariable long id, @Valid @RequestBody Review body) { publishing.reviewVerification(id, body); }

    @GetMapping("/support")
    List<Map<String,Object>> support() { return publishing.support(null); }

    @PutMapping("/support/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void respond(@PathVariable long id, @Valid @RequestBody SupportResponse body) { publishing.respond(id, body); }
}
