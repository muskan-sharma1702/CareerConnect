package edu.cdgi.careerconnect.controller;

import edu.cdgi.careerconnect.dto.Api.*;
import edu.cdgi.careerconnect.entity.Types.Role;
import edu.cdgi.careerconnect.service.Accounts;
import edu.cdgi.careerconnect.service.Placement;
import edu.cdgi.careerconnect.service.AdminWorkspace;
import java.security.Principal;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final Placement placement;
    private final Accounts accounts;
    private final AdminWorkspace workspace;

    public AdminController(Placement placement, Accounts accounts, AdminWorkspace workspace) {
        this.placement = placement;
        this.accounts = accounts;
        this.workspace = workspace;
    }

    @GetMapping("/overview")
    Map<String, Long> overview() {
        return placement.adminOverview();
    }

    @GetMapping("/accounts")
    List<AccountView> accounts(@RequestParam Role role) {
        return accounts.list(role);
    }

    @PutMapping("/accounts/{id}")
    AccountView account(Principal actor,@PathVariable long id, @Valid @RequestBody AdministrationController.Access body) {
        return workspace.account(actor.getName(),id,body.enabled(),body.reason(),body.password());
    }

    @GetMapping("/jobs")
    List<JobView> jobs() {
        return placement.allJobs();
    }

    @PutMapping("/jobs/{id}/approval")
    JobView approve(Principal actor,@PathVariable long id, @Valid @RequestBody Decision body) {
        workspace.moderateJob(actor.getName(),id,body.approval(),body.note());
        return jobs().stream().filter(job->job.id()==id).findFirst().orElseThrow();
    }

    @PostMapping("/jobs/{id}/close")
    JobView close(Principal actor,@PathVariable long id) {
        workspace.close(actor.getName(),id,"Closed through job moderation.");
        return jobs().stream().filter(job->job.id()==id).findFirst().orElseThrow();
    }

    @GetMapping("/applications")
    List<ApplicationView> applications() {
        return placement.allApplications();
    }
}
