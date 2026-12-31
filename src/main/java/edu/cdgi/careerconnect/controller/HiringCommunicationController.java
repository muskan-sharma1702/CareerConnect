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
@RequestMapping("/api/{role:recruiter|student}/hiring")
public class HiringCommunicationController {
    private final RecruitmentInteractions interactions;
    public HiringCommunicationController(RecruitmentInteractions interactions) { this.interactions = interactions; }

    @GetMapping("/interviews")
    List<Map<String,Object>> interviews(Principal user, @PathVariable String role) {
        return interactions.interviews(user.getName(), recruiter(role));
    }

    @PutMapping("/interviews/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void schedule(Principal user, @PathVariable long id, @PathVariable String role, @Valid @RequestBody InterviewEdit body) {
        requireRecruiter(role);
        interactions.schedule(user.getName(), id, body);
    }

    @DeleteMapping("/interviews/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancel(Principal user, @PathVariable long id, @PathVariable String role) {
        requireRecruiter(role);
        interactions.cancel(user.getName(), id);
    }

    @GetMapping("/threads")
    List<Map<String,Object>> threads(Principal user, @PathVariable String role) {
        return interactions.threads(user.getName(), recruiter(role));
    }

    @GetMapping("/threads/{id}")
    List<Map<String,Object>> messages(Principal user, @PathVariable long id, @PathVariable String role) {
        return interactions.messages(user.getName(), recruiter(role), id);
    }

    @PostMapping("/threads/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void message(Principal user, @PathVariable long id, @PathVariable String role, @Valid @RequestBody MessageEdit body) {
        interactions.send(user.getName(), recruiter(role), id, body.body());
    }

    @PostMapping("/threads/{id}/read") @ResponseStatus(HttpStatus.NO_CONTENT)
    void read(Principal user, @PathVariable long id, @PathVariable String role) {
        interactions.markRead(user.getName(), recruiter(role), id);
    }

    private boolean recruiter(String role) { return "recruiter".equals(role); }

    private void requireRecruiter(String role) {
        if (!recruiter(role)) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN,
                "Only the recruiter can schedule or cancel interviews.");
        }
    }
}
