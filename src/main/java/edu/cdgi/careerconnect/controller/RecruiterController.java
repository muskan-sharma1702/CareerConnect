package edu.cdgi.careerconnect.controller;

import edu.cdgi.careerconnect.dto.Api.*;
import edu.cdgi.careerconnect.service.Placement;
import edu.cdgi.careerconnect.service.Profiles;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/recruiter")
public class RecruiterController {
    private final Placement placement;
    private final Profiles profiles;

    public RecruiterController(Placement placement, Profiles profiles) {
        this.placement = placement;
        this.profiles = profiles;
    }

    @GetMapping("/overview")
    Map<String, Long> overview(Principal principal) {
        return placement.recruiterOverview(principal.getName());
    }

    @GetMapping("/profile")
    CompanyView company(Principal principal) {
        return profiles.company(principal.getName());
    }

    @PutMapping("/profile")
    CompanyView saveCompany(Principal principal, @Valid @RequestBody CompanyEdit body) {
        return profiles.editCompany(principal.getName(), body);
    }

    @GetMapping("/jobs")
    List<JobView> jobs(Principal principal) {
        return placement.recruiterJobs(principal.getName());
    }

    @PostMapping("/jobs")
    @ResponseStatus(HttpStatus.CREATED)
    JobView create(Principal principal, @Valid @RequestBody JobEdit body) {
        return placement.saveJob(principal.getName(), null, body);
    }

    @PutMapping("/jobs/{id}")
    JobView edit(Principal principal, @PathVariable long id, @Valid @RequestBody JobEdit body) {
        return placement.saveJob(principal.getName(), id, body);
    }

    @PostMapping("/jobs/{id}/close")
    JobView close(Principal principal, @PathVariable long id) {
        return placement.closeJob(principal.getName(), id);
    }

    @GetMapping("/jobs/{id}/applications")
    List<ApplicationView> applicants(Principal principal, @PathVariable long id) {
        return placement.applicants(principal.getName(), id);
    }

    @GetMapping("/applications/{id}/profile")
    StudentView applicant(Principal principal, @PathVariable long id) {
        return placement.applicantProfile(principal.getName(), id);
    }

    @PutMapping("/applications/{id}/stage")
    ApplicationView stage(Principal principal, @PathVariable long id, @Valid @RequestBody StageEdit body) {
        return placement.updateApplication(principal.getName(), id, body);
    }
}
