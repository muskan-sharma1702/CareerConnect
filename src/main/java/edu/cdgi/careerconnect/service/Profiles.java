package edu.cdgi.careerconnect.service;

import edu.cdgi.careerconnect.dto.Api.*;
import edu.cdgi.careerconnect.dto.StudentApi.CertificateEdit;
import edu.cdgi.careerconnect.entity.*;
import edu.cdgi.careerconnect.repository.*;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static edu.cdgi.careerconnect.exception.ApiException.*;

@Service
@Transactional
public class Profiles {
    public enum Section { SKILLS, EDUCATION, PROJECTS, CERTIFICATIONS }

    private final StudentRepository students;
    private final RecruiterRepository recruiters;
    private final SkillRepository skills;
    private final EducationRepository education;
    private final ProjectRepository projects;
    private final CertificationRepository certifications;
    private final EntityManager entityManager;
    private final StudentPortfolio portfolio;

    public Profiles(StudentRepository students, RecruiterRepository recruiters, SkillRepository skills,
                    EducationRepository education, ProjectRepository projects, CertificationRepository certifications,
                    EntityManager entityManager, StudentPortfolio portfolio) {
        this.students = students;
        this.recruiters = recruiters;
        this.skills = skills;
        this.education = education;
        this.projects = projects;
        this.certifications = certifications;
        this.entityManager = entityManager;
        this.portfolio = portfolio;
    }

    Student student(String email) {
        return students.findByAccountEmail(email).orElseThrow(() -> missing("Student profile not found."));
    }

    Recruiter recruiter(String email) {
        return recruiters.findByAccountEmail(email).orElseThrow(() -> missing("Company profile not found."));
    }

    @Transactional(readOnly=true)
    public StudentView studentProfile(String email) {
        return view(student(email));
    }

    StudentView view(Student student) {
        var skillItems = items(skills, student.id);
        var educationItems = items(education, student.id);
        var projectItems = items(projects, student.id);
        var certificateItems = items(certifications, student.id);
        return new StudentView(Accounts.view(student.account), student.phone, student.location, student.qualification,
            student.bio, skillItems, educationItems, projectItems, certificateItems,
            portfolio.summarize(student, skillItems, educationItems, projectItems, certificateItems));
    }

    public StudentView editStudent(String email, StudentEdit body) {
        Accounts.validatePhone(body.phone());
        Student student = student(email);
        student.account.name = body.name().strip();
        student.phone = body.phone();
        student.location = body.location();
        student.qualification = body.qualification();
        student.bio = body.bio();
        return view(student);
    }

    @Transactional(readOnly=true)
    public long studentId(String email) {
        return student(email).id;
    }

    @Transactional(readOnly=true)
    public CompanyView company(String email) {
        return companyView(recruiter(email));
    }

    public CompanyView editCompany(String email, CompanyEdit body) {
        Recruiter recruiter = recruiter(email);
        recruiter.account.name = body.name().strip();
        recruiter.companyName = body.companyName().strip();
        recruiter.location = body.location();
        recruiter.website = body.website();
        recruiter.description = body.description();
        return companyView(recruiter);
    }

    public ProfileItemView saveItem(String email, Section section, Long id, ProfileItemEdit body) {
        Student student = student(email);
        ProfileItem item = id == null ? create(section) : findItem(section, id, student.id);
        item.student = student;
        item.title = body.title().strip();
        String detail = body.detail().strip();
        int maximum = switch (section) {
            case SKILLS -> 100;
            case EDUCATION, CERTIFICATIONS -> 160;
            case PROJECTS -> 1200;
        };
        if (detail.length() > maximum) throw bad("Use at most " + maximum + " characters for this item’s details.");
        switch (item) {
            case Skill entry -> entry.level = detail;
            case Education entry -> {
                entry.institution = detail;
                entry.graduationYear = body.year();
            }
            case Project entry -> entry.description = detail;
            case Certification entry -> {
                entry.issuer = detail;
                entry.credentialYear = body.year();
            }
            default -> throw new IllegalStateException("Unknown profile item");
        }
        if (id == null) entityManager.persist(item);
        return itemView(item);
    }

    public void deleteItem(String email, Section section, long id) {
        entityManager.remove(findItem(section, id, student(email).id));
    }

    public ProfileItemView saveCertificate(String email, Long id, CertificateEdit body) {
        ProfileItemView item = saveItem(email, Section.CERTIFICATIONS, id,
            new ProfileItemEdit(body.title(), body.issuer(), body.issueDate().getYear()));
        long studentId = student(email).id;
        portfolio.certificateDate(studentId, item.id(), body.issueDate());
        if (body.file() != null && !body.file().isEmpty()) {
            portfolio.upload(studentId, StudentPortfolio.certificateSlot(item.id()), item.id(), body.file());
        }
        return item;
    }

    private ProfileItem findItem(Section section, long id, long studentId) {
        ProfileItemRepository<?> repository = switch (section) {
            case SKILLS -> skills;
            case EDUCATION -> education;
            case PROJECTS -> projects;
            case CERTIFICATIONS -> certifications;
        };
        return repository.findByIdAndStudentId(id, studentId).orElseThrow(() -> missing("Profile item not found."));
    }

    private ProfileItem create(Section section) {
        return switch (section) {
            case SKILLS -> new Skill();
            case EDUCATION -> new Education();
            case PROJECTS -> new Project();
            case CERTIFICATIONS -> new Certification();
        };
    }

    private List<ProfileItemView> items(ProfileItemRepository<?> repository, long studentId) {
        return repository.findByStudentIdOrderByCreatedAtDesc(studentId).stream().map(this::itemView).toList();
    }

    private ProfileItemView itemView(ProfileItem item) {
        return switch (item) {
            case Skill entry -> new ProfileItemView(entry.id, entry.title, entry.level, null);
            case Education entry -> new ProfileItemView(entry.id, entry.title, entry.institution, entry.graduationYear);
            case Project entry -> new ProfileItemView(entry.id, entry.title, entry.description, null);
            case Certification entry -> new ProfileItemView(entry.id, entry.title, entry.issuer, entry.credentialYear);
            default -> throw new IllegalStateException("Unknown profile item");
        };
    }

    private CompanyView companyView(Recruiter recruiter) {
        return new CompanyView(Accounts.view(recruiter.account), recruiter.companyName, recruiter.location,
            recruiter.website, recruiter.description);
    }
}
