package edu.cdgi.careerconnect.controller;

import edu.cdgi.careerconnect.dto.Api.*;
import edu.cdgi.careerconnect.service.Placement;
import edu.cdgi.careerconnect.service.RecruitmentAnalytics;
import edu.cdgi.careerconnect.dto.RecruitmentApi.Source;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import edu.cdgi.careerconnect.service.Profiles;
import edu.cdgi.careerconnect.service.Profiles.Section;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/student")
public class StudentController {
    private final Placement placement;
    private final Profiles profiles;
    private final RecruitmentAnalytics analytics;

    public StudentController(Placement placement, Profiles profiles, RecruitmentAnalytics analytics) {
        this.placement = placement;
        this.profiles = profiles;
        this.analytics = analytics;
    }

    @GetMapping("/overview")
    Map<String, Long> overview(Principal principal) {
        return placement.studentOverview(principal.getName());
    }

    @GetMapping("/profile")
    StudentView profile(Principal principal) {
        return profiles.studentProfile(principal.getName());
    }

    @PutMapping("/profile")
    StudentView saveProfile(Principal principal, @Valid @RequestBody StudentEdit body) {
        return profiles.editStudent(principal.getName(), body);
    }

    @PostMapping("/profile/{section}")
    @ResponseStatus(HttpStatus.CREATED)
    ProfileItemView add(Principal principal, @PathVariable Section section, @Valid @RequestBody ProfileItemEdit body) {
        return profiles.saveItem(principal.getName(), section, null, body);
    }

    @PutMapping("/profile/{section}/{id}")
    ProfileItemView edit(Principal principal, @PathVariable Section section, @PathVariable long id,
                         @Valid @RequestBody ProfileItemEdit body) {
        return profiles.saveItem(principal.getName(), section, id, body);
    }

    @DeleteMapping("/profile/{section}/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(Principal principal, @PathVariable Section section, @PathVariable long id) {
        profiles.deleteItem(principal.getName(), section, id);
    }

    @GetMapping("/applications")
    List<ApplicationView> applications(Principal principal) {
        return placement.studentApplications(principal.getName());
    }

    @PostMapping("/jobs/{id}/applications")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional(isolation=Isolation.READ_COMMITTED)
    ApplicationView apply(Principal principal, @PathVariable long id, HttpServletRequest request) {
        ApplicationView view = placement.apply(principal.getName(), id);
        Object tag = request.getSession().getAttribute("source:" + id % 256);
        String prefix = id + ":";
        Source source = tag instanceof String text && text.startsWith(prefix) ?
            Source.valueOf(text.substring(prefix.length())) : Source.CAREERCONNECT;
        analytics.recordSource(view.id(), source);
        return view;
    }
}
