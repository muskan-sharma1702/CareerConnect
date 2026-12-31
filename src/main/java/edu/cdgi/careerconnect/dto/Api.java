package edu.cdgi.careerconnect.dto;

import edu.cdgi.careerconnect.entity.Types.*;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class Api {
    private Api() {}

    public record Registration(
        @NotBlank @Size(max=100) String name,
        @NotBlank @Email @Size(max=254) String email,
        @NotBlank @Size(min=10, max=72) String password,
        @Size(max=140) String companyName) {}

    public record PasswordChange(@NotBlank String currentPassword,
        @NotBlank @Size(min=10, max=72) String newPassword) {}

    public record AccountView(long id, String name, String email, Role role, boolean enabled, Instant createdAt) {}
    public record AccountState(@NotNull Boolean enabled) {}

    public record StudentEdit(@NotBlank @Size(max=100) String name,
        @Size(max=32) String phone, @Size(max=120) String location,
        @Size(max=120) String qualification, @Size(max=1500) String bio) {}

    public record ProfileItemEdit(@NotBlank @Size(max=160) String title,
        @NotBlank @Size(max=1200) String detail, @Min(1900) @Max(2200) Integer year) {}

    public record ProfileItemView(long id, String title, String detail, Integer year) {}
    public record StudentView(AccountView account, String phone, String location, String qualification, String bio,
        List<ProfileItemView> skills, List<ProfileItemView> education, List<ProfileItemView> projects,
        List<ProfileItemView> certifications, StudentApi.Portfolio portfolio) {}

    public record CompanyEdit(@NotBlank @Size(max=100) String name, @NotBlank @Size(max=140) String companyName,
        @Size(max=120) String location, @Size(max=255) String website, @Size(max=2000) String description) {}

    public record CompanyView(AccountView account, String companyName, String location, String website, String description) {}

    public record JobEdit(@NotBlank @Size(max=140) String title, @NotBlank @Size(max=140) String companyName,
        @NotBlank @Size(max=6000) String description, @NotBlank @Size(max=1000) String skills,
        @NotBlank @Size(max=1500) String eligibility, @NotBlank @Size(max=120) String qualification,
        @NotBlank @Size(max=120) String location, @NotNull Employment employment,
        @Size(max=120) String salary, @NotNull LocalDate deadline) {}

    public record JobView(long id, String title, String companyName, String description, String skills, String eligibility,
        String qualification, String location, Employment employment, String salary, LocalDate deadline,
        Approval approval, Availability availability, String reviewNote, Instant createdAt) {}

    public record Decision(@NotNull Approval approval, @Size(max=500) String note) {}
    public record StageEdit(@NotNull Stage stage) {}
    public record ApplicationView(long id, long jobId, String jobTitle, String companyName,
        String studentName, Stage stage, Instant createdAt, Instant updatedAt) {}
}
