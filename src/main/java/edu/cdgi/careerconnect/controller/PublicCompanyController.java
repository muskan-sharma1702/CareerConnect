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
@RequestMapping("/api/public")
public class PublicCompanyController {
    private final RecruitmentPublishing publishing;
    public PublicCompanyController(RecruitmentPublishing publishing) { this.publishing = publishing; }

    @GetMapping("/announcements")
    List<Map<String,Object>> posts() { return publishing.posts("public", null); }

    @GetMapping("/announcements/{id}/image")
    ResponseEntity<byte[]> image(@PathVariable long id) {
        return RecruitmentController.file(publishing.postImage(id), MediaType.IMAGE_PNG, null);
    }

    @GetMapping("/companies/{id}")
    Map<String,Object> company(@PathVariable long id) { return publishing.identity(id); }

    @GetMapping("/companies/{id}/logo")
    ResponseEntity<byte[]> logo(@PathVariable long id) {
        return RecruitmentController.file(publishing.logo(id), MediaType.IMAGE_PNG, null);
    }
}
