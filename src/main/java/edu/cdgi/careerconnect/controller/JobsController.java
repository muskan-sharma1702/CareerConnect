package edu.cdgi.careerconnect.controller;

import edu.cdgi.careerconnect.dto.Api.*;
import edu.cdgi.careerconnect.entity.Types.Employment;
import edu.cdgi.careerconnect.service.Placement;
import edu.cdgi.careerconnect.service.RecruitmentAnalytics;
import edu.cdgi.careerconnect.service.RecruitmentPublishing;
import edu.cdgi.careerconnect.repository.RecruitmentRepository;
import edu.cdgi.careerconnect.dto.RecruitmentApi.Source;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/jobs")
public class JobsController {
    private final Placement placement;
    private final RecruitmentAnalytics analytics;
    private final RecruitmentPublishing publishing;
    private final RecruitmentRepository data;

    public JobsController(Placement placement, RecruitmentAnalytics analytics, RecruitmentPublishing publishing, RecruitmentRepository data) {
        this.placement = placement;
        this.analytics = analytics;
        this.publishing = publishing;
        this.data = data;
    }

    @GetMapping
    List<JobView> jobs(@RequestParam(defaultValue="") String title, @RequestParam(defaultValue="") String company,
                       @RequestParam(defaultValue="") String location, @RequestParam(defaultValue="") String skills,
                       @RequestParam(required=false) Employment employment, @RequestParam(defaultValue="0") int page,
                       @RequestParam(defaultValue="12") int size) {
        return placement.discover(title, company, location, skills, employment, page, size);
    }

    @GetMapping("/{id}")
    JobView job(@PathVariable long id, @RequestParam(required=false) Source source, HttpServletRequest request) {
        JobView job = placement.publicJob(id);
        if (!request.isUserInRole("RECRUITER") && !request.isUserInRole("ADMIN")) {
            var session = request.getSession();
            if (source != null) {
                String key = "source:" + id % 256;
                Object existing = session.getAttribute(key);
                if (source != Source.DIRECT || !(existing instanceof String tagged) || !tagged.startsWith(id + ":")) {
                    session.setAttribute(key, id + ":" + source.name());
                }
            }
            analytics.recordView(id, session);
        }
        return job;
    }

    @GetMapping("/{id}/company")
    Map<String,Object> company(@PathVariable long id) {
        placement.publicJob(id);
        return publishing.identity(RecruitmentRepository.number(
            data.one("SELECT recruiter_id FROM jobs WHERE id=?", id), "recruiter_id"));
    }
}
