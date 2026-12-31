package edu.cdgi.careerconnect.dto;

import edu.cdgi.careerconnect.dto.Api.ApplicationView;
import edu.cdgi.careerconnect.entity.Types.*;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.format.annotation.DateTimeFormat;

public final class StudentApi {
    private StudentApi() {}

    public record EmailAddress(@NotBlank @Email @Size(max=254) String email) {}

    public record Signup(@NotBlank @Size(max=100) String name, @NotBlank @Email @Size(max=254) String email,
        @NotBlank @Size(min=10,max=72) String password,
        @NotBlank @Pattern(regexp="\\+?[0-9 ()-]{7,31}") String phone,
        @NotBlank @Pattern(regexp="[0-9]{6}") String code) {}

    public record EmailChange(@NotBlank @Email @Size(max=254) String email,
        @NotBlank @Size(max=72) String currentPassword, @NotBlank @Pattern(regexp="[0-9]{6}") String code) {}

    public record DeleteAccount(@NotBlank @Size(max=72) String currentPassword, @NotBlank String confirmation) {}
    public record DetailsEdit(@Size(max=500) String interests, @Size(max=2000) String experience) {}
    public record CertificateEdit(@NotBlank @Size(max=160) String title, @NotBlank @Size(max=160) String issuer,
        @NotNull @PastOrPresent @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate issueDate, MultipartFile file) {}
    public record CertificateInfo(LocalDate issueDate, String filename) {}
    public record Score(int percent, Map<String, Integer> points) {}
    public record Portfolio(String interests, String experience, boolean photo, String resume,
        Map<Long, CertificateInfo> certificates, int completion, List<String> missing, Score strength) {}
    public record Opportunity(long id, String title, String company, String location, Employment type,
        LocalDate deadline, long daysLeft, List<String> matches) {}
    public record Notice(String key, String title, String message, boolean unread) {}
    public record Dashboard(Portfolio portfolio, Map<Stage, Long> counts, List<ApplicationView> recent,
        List<Opportunity> recommendations, List<Opportunity> deadlines, List<Notice> notices) {}
    public record AtsCheck(int score, Map<String, Integer> points, List<String> feedback) {}
}
