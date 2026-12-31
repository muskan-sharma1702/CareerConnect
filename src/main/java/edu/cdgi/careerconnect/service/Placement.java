package edu.cdgi.careerconnect.service;

import edu.cdgi.careerconnect.dto.Api.*;
import edu.cdgi.careerconnect.entity.*;
import edu.cdgi.careerconnect.entity.Types.*;
import edu.cdgi.careerconnect.repository.*;
import java.time.Clock;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import static edu.cdgi.careerconnect.exception.ApiException.*;

@Service
@Transactional
public class Placement {
    private final JobRepository jobs;
    private final JobApplicationRepository applications;
    private final AccountRepository accounts;
    private final Profiles profiles;
    private final Clock clock;

    public Placement(JobRepository jobs, JobApplicationRepository applications, AccountRepository accounts,
                     Profiles profiles, Clock clock) {
        this.jobs = jobs;
        this.applications = applications;
        this.accounts = accounts;
        this.profiles = profiles;
        this.clock = clock;
    }

    @Transactional(readOnly=true)
    public List<JobView> discover(String title, String company, String location, String skills, Employment employment,
                                 int page, int size) {
        if (page < 0 || size < 1 || size > 50) throw bad("Choose a valid page and a page size from 1 to 50.");
        return jobs.discover(Approval.APPROVED, today(), contains(title), contains(company), contains(location),
            contains(skills), employment, PageRequest.of(page, size)).stream().map(job -> jobView(job, false)).toList();
    }

    @Transactional(readOnly=true)
    public JobView publicJob(long id) {
        Job job = jobs.findById(id).filter(this::accepting).orElseThrow(() -> missing("This opportunity is unavailable."));
        return jobView(job, false);
    }

    public JobView saveJob(String email, Long id, JobEdit body) {
        if (body.deadline().isBefore(today())) throw bad("Choose today or a future date for the deadline.");
        Recruiter recruiter = profiles.recruiter(email);
        Job job = id == null ? new Job() : ownedJobLocked(recruiter, id);
        if (job.closed) throw conflict("This job is closed.");
        job.recruiter = recruiter;
        job.title = body.title().strip();
        job.companyName = body.companyName().strip();
        job.description = body.description().strip();
        job.skills = body.skills().strip();
        job.eligibility = body.eligibility().strip();
        job.qualification = body.qualification().strip();
        job.location = body.location().strip();
        job.employment = body.employment();
        job.salary = body.salary();
        job.deadline = body.deadline();
        job.approval = Approval.PENDING;
        job.reviewNote = null;
        return jobView(jobs.saveAndFlush(job));
    }

    public JobView closeJob(String email, long id) {
        Job job = email == null ? lock(id) : ownedJobLocked(profiles.recruiter(email), id);
        job.closed = true;
        return jobView(job);
    }

    public JobView reviewJob(long id, Decision body) {
        if (body.approval() == Approval.PENDING) throw bad("Choose Approve or Reject.");
        Job job = lock(id);
        if (job.closed) throw conflict("This job is closed.");
        if (body.approval() == Approval.APPROVED && job.availability(today()) == Availability.EXPIRED) {
            throw conflict("The application deadline has passed.");
        }
        if (body.approval() == Approval.APPROVED && !jobs.publishable(id)) {
            throw conflict("Company verification is required before this job can be published.");
        }
        job.approval = body.approval();
        job.reviewNote = body.note();
        return jobView(job);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public ApplicationView apply(String email, long id) {
        Student student = profiles.student(email);
        // Approval, editing, closing and applying share this lock so the check and insert are atomic.
        Job job = lock(id);
        if (!accepting(job)) throw conflict("This job is no longer accepting applications.");
        if (applications.existsByStudentIdAndJobId(student.id, id)) throw conflict("You have already applied for this job.");
        JobApplication application = new JobApplication();
        application.student = student;
        application.job = job;
        return applicationView(applications.saveAndFlush(application));
    }

    @Transactional(readOnly=true)
    public List<JobView> recruiterJobs(String email) {
        return jobs.findByRecruiterIdOrderByCreatedAtDesc(profiles.recruiter(email).id).stream().map(this::jobView).toList();
    }

    @Transactional(readOnly=true)
    public List<ApplicationView> applicants(String email, long jobId) {
        Recruiter recruiter = profiles.recruiter(email);
        jobs.findById(jobId).filter(job -> job.recruiter.id.equals(recruiter.id))
            .orElseThrow(() -> missing("Job not found."));
        return applications.findByJobIdOrderByCreatedAtDesc(jobId).stream().map(this::applicationView).toList();
    }

    @Transactional(readOnly=true)
    public StudentView applicantProfile(String email, long applicationId) {
        return profiles.view(ownedApplication(email, applicationId).student);
    }

    public ApplicationView updateApplication(String email, long id, StageEdit body) {
        JobApplication application = ownedApplication(email, id);
        application.stage = body.stage();
        return applicationView(applications.saveAndFlush(application));
    }

    @Transactional(readOnly=true)
    public List<ApplicationView> studentApplications(String email) {
        return applications.findByStudentIdOrderByCreatedAtDesc(profiles.student(email).id)
            .stream().map(this::applicationView).toList();
    }

    @Transactional(readOnly=true)
    public List<JobView> allJobs() {
        return jobs.findAllByOrderByCreatedAtDesc().stream().map(this::jobView).toList();
    }

    @Transactional(readOnly=true)
    public List<ApplicationView> allApplications() {
        return applications.findAllByOrderByCreatedAtDesc().stream().map(this::applicationView).toList();
    }

    @Transactional(readOnly=true)
    public Map<String, Long> studentOverview(String email) {
        var entries = applications.findByStudentIdOrderByCreatedAtDesc(profiles.student(email).id);
        return Map.of("Applications", (long) entries.size(),
            "In progress", entries.stream().filter(entry -> switch (entry.stage) {
                case UNDER_REVIEW, SHORTLISTED, INTERVIEW_SCHEDULED -> true;
                default -> false;
            }).count(),
            "Selected", entries.stream().filter(entry -> entry.stage == Stage.SELECTED).count(),
            "Open opportunities", jobs.countByApprovalAndClosedFalseAndDeadlineGreaterThanEqual(Approval.APPROVED, today()));
    }

    @Transactional(readOnly=true)
    public Map<String, Long> recruiterOverview(String email) {
        long id = profiles.recruiter(email).id;
        var postings = jobs.findByRecruiterIdOrderByCreatedAtDesc(id);
        return Map.of("Job postings", (long) postings.size(),
            "Pending review", postings.stream().filter(job -> job.approval == Approval.PENDING).count(),
            "Live jobs", postings.stream().filter(this::accepting).count(),
            "Applications", (long) applications.findByJobRecruiterIdOrderByCreatedAtDesc(id).size());
    }

    @Transactional(readOnly=true)
    public Map<String, Long> adminOverview() {
        return Map.of("Students", accounts.countByRole(Role.STUDENT), "Recruiters", accounts.countByRole(Role.RECRUITER),
            "Pending review", jobs.countByApproval(Approval.PENDING), "Applications", applications.count(),
            "Live jobs", jobs.countByApprovalAndClosedFalseAndDeadlineGreaterThanEqual(Approval.APPROVED, today()),
            "Job postings", jobs.count());
    }

    private String contains(String input) {
        if (input == null) return "%";
        if (input.length() > 160) throw bad("Search filters must be at most 160 characters.");
        return "%" + input.strip().toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }

    private Job lock(long id) {
        return jobs.lockById(id).orElseThrow(() -> missing("Job not found."));
    }

    private Job ownedJobLocked(Recruiter recruiter, long id) {
        Job job = lock(id);
        if (!job.recruiter.id.equals(recruiter.id)) throw missing("Job not found.");
        return job;
    }

    private JobApplication ownedApplication(String email, long id) {
        long recruiter = profiles.recruiter(email).id;
        return applications.findById(id).filter(entry -> entry.job.recruiter.id.equals(recruiter))
            .orElseThrow(() -> missing("Application not found."));
    }

    private boolean accepting(Job job) {
        return job.approval == Approval.APPROVED && job.availability(today()) == Availability.OPEN && jobs.publishable(job.id);
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    private JobView jobView(Job job) {
        return jobView(job, true);
    }

    private JobView jobView(Job job, boolean includeReviewNote) {
        return new JobView(job.id, job.title, job.companyName, job.description, job.skills, job.eligibility,
            job.qualification, job.location, job.employment, job.salary, job.deadline, job.approval,
            job.availability(today()), includeReviewNote ? job.reviewNote : null, job.createdAt);
    }

    private ApplicationView applicationView(JobApplication entry) {
        return new ApplicationView(entry.id, entry.job.id, entry.job.title, entry.job.companyName,
            entry.student.account.name, entry.stage, entry.createdAt, entry.updatedAt);
    }
}
