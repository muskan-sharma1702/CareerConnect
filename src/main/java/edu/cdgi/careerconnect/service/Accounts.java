package edu.cdgi.careerconnect.service;

import edu.cdgi.careerconnect.dto.Api.*;
import edu.cdgi.careerconnect.dto.StudentApi.Signup;
import jakarta.persistence.EntityManager;
import edu.cdgi.careerconnect.entity.*;
import edu.cdgi.careerconnect.entity.Types.Role;
import edu.cdgi.careerconnect.repository.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.List;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static edu.cdgi.careerconnect.exception.ApiException.*;

@Service
@Transactional
public class Accounts {
    private final AccountRepository accounts;
    private final StudentRepository students;
    private final RecruiterRepository recruiters;
    private final PasswordEncoder passwords;
    private final EntityManager entityManager;

    public Accounts(AccountRepository accounts, StudentRepository students, RecruiterRepository recruiters,
                    PasswordEncoder passwords, EntityManager entityManager) {
        this.accounts = accounts;
        this.students = students;
        this.recruiters = recruiters;
        this.passwords = passwords;
        this.entityManager = entityManager;
    }

    public static String emailKey(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    public static AccountView view(Account account) {
        return new AccountView(account.id, account.name, account.email, account.role, account.enabled, account.createdAt);
    }

    public AccountView register(Role role, Registration request) {
        if (role != Role.RECRUITER) throw bad("Choose recruiter registration.");
        if (request.companyName() == null || request.companyName().isBlank()) {
            throw bad("Company name is required.");
        }
        Account account = create(request.name(), request.email(), request.password(), role);
        Recruiter recruiter = new Recruiter();
        recruiter.account = account;
        recruiter.companyName = request.companyName().strip();
        recruiters.save(recruiter);
        return view(account);
    }

    public AccountView registerStudent(Signup request) {
        validatePhone(request.phone());
        Account account = create(request.name(), request.email(), request.password(), Role.STUDENT);
        Student student = new Student();
        student.account = account;
        student.phone = request.phone().strip();
        students.save(student);
        saveVerifiedEmail(account);
        return view(account);
    }

    public static void validatePhone(String phone) {
        if (phone == null || !phone.strip().matches("\\+?[0-9 ()-]{7,31}")) {
            throw bad("Enter a valid phone number.");
        }
        int digits = phone.replaceAll("[^0-9]", "").length();
        if (digits < 7 || digits > 15) throw bad("Enter a phone number with 7 to 15 digits.");
    }

    public void changeEmail(String email, String newEmail, String password) {
        Account account = account(email);
        requirePassword(account, password);
        String key = emailKey(newEmail);
        if (accounts.findByEmail(key).isPresent()) throw conflict("An account already uses this email address.");
        account.email = key;
        accounts.flush();
        saveVerifiedEmail(account);
    }

    private void saveVerifiedEmail(Account account) {
        entityManager.createNativeQuery("""
            INSERT INTO platform_email_verifications(account_id,email,mode,verified_at)
            VALUES(:id,:email,'LOCAL_DEMO',UTC_TIMESTAMP(6)) AS incoming
            ON DUPLICATE KEY UPDATE email=incoming.email,mode=incoming.mode,verified_at=incoming.verified_at
            """).setParameter("id",account.id).setParameter("email",account.email).executeUpdate();
    }

    @Transactional(readOnly=true)
    public void confirmPassword(String email, String password) {
        if (password == null || password.isBlank()) throw bad("Confirm your current password to continue.");
        requirePassword(account(email), password);
    }

    public void deleteRecruiter(String email, String password, String confirmation) {
        if (!"DELETE".equals(confirmation)) throw bad("Type DELETE to confirm account deletion.");
        Account account = account(email);
        requirePassword(account, password);
        Recruiter recruiter = recruiters.findByAccountEmail(email).orElseThrow(() -> missing("Company profile not found."));
        // Keep hiring history visible to applicants. Remove the employer login and private company files.
        entityManager.createQuery("update Job j set j.closed=true where j.recruiter.id=:id")
            .setParameter("id", recruiter.id).executeUpdate();
        for (String table : List.of("recruiter_settings", "recruiter_verifications", "company_announcements", "recruiter_support_requests")) {
            entityManager.createNativeQuery("DELETE FROM " + table + " WHERE recruiter_id=:id")
                .setParameter("id", recruiter.id).executeUpdate();
        }
        account.enabled = false;
        account.email = "deleted-" + java.util.UUID.randomUUID() + "@invalid.example";
        account.name = "Deleted recruiter";
        account.passwordHash = encode(java.util.UUID.randomUUID().toString());
        recruiter.website = null;
        recruiter.description = null;
        recruiter.location = null;
    }

    public void deleteStudent(String email, String password, String confirmation) {
        if (!"DELETE".equals(confirmation)) throw bad("Type DELETE to confirm account deletion.");
        Student student = students.findByAccountEmail(email).orElseThrow(() -> missing("Student profile not found."));
        requirePassword(student.account, password);
        // The existing schema retains explicit foreign keys. Child rows are removed in dependency order.
        for (String entity : List.of("JobApplication", "Skill", "Education", "Project", "Certification")) {
            entityManager.createQuery("delete from " + entity + " e where e.student.id = :id")
                .setParameter("id", student.id).executeUpdate();
        }
        Account account = student.account;
        students.delete(student);
        students.flush();
        accounts.delete(account);
    }

    public void initializeAdmin(Registration request) {
        if (!accounts.existsByRole(Role.ADMIN)) {
            create(request.name(), request.email(), request.password(), Role.ADMIN);
        }
    }

    private Account create(String name, String email, String password, Role role) {
        String key = emailKey(email);
        if (accounts.findByEmail(key).isPresent()) throw conflict("An account already uses this email address.");
        Account account = new Account();
        account.email = key;
        account.name = name.strip();
        account.passwordHash = encode(password);
        account.role = role;
        return accounts.saveAndFlush(account);
    }

    private String encode(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) throw bad("Use a password of at most 72 UTF-8 bytes.");
        return passwords.encode(password);
    }

    @Transactional(readOnly=true)
    public AccountView current(String email) {
        return view(account(email));
    }

    public void changePassword(String email, PasswordChange request) {
        Account account = account(email);
        requirePassword(account, request.currentPassword());
        account.passwordHash = encode(request.newPassword());
    }

    private void requirePassword(Account account, String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72 ||
            !passwords.matches(password, account.passwordHash)) {
            throw bad("The current password is incorrect.");
        }
    }

    @Transactional(readOnly=true)
    public List<AccountView> list(Role role) {
        if (role == Role.ADMIN) throw bad("Choose student or recruiter accounts.");
        return accounts.findByRoleOrderByCreatedAtDesc(role).stream().map(Accounts::view).toList();
    }

    public AccountView status(long id, boolean enabled) {
        Account account = accounts.findById(id).orElseThrow(() -> missing("Account not found."));
        if (account.role == Role.ADMIN) throw bad("Administrator accounts cannot be changed here.");
        account.enabled = enabled;
        return view(account);
    }

    private Account account(String email) {
        return accounts.findByEmail(email).orElseThrow(() -> missing("Account not found."));
    }
}
