package edu.cdgi.careerconnect.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.Map;
import org.springframework.web.multipart.MultipartFile;

public final class AdminApi {
    private AdminApi() {}
    public enum CaseState { SUBMITTED, PAYMENT_PENDING, UNDER_REVIEW, ADDITIONAL_INFORMATION_REQUIRED,
        VIDEO_VERIFICATION_SCHEDULED, APPROVED, REJECTED, SUSPENDED, REVOKED }
    public enum Check { EMAIL, PHONE, COMPANY, WEBSITE, DOMAIN, ADDRESS, DOCUMENTS, HR_AUTHORIZATION, VIDEO_OR_ALTERNATIVE, PAYMENT }
    public enum CheckState { PENDING, VERIFIED, REJECTED, NOT_APPLICABLE }
    public enum FileState { PENDING, VERIFIED, REJECTED, REPLACEMENT_REQUIRED }
    public enum ComplaintState { OPEN, UNDER_INVESTIGATION, RESOLVED, DISMISSED }
    public enum Category { FAKE_JOB, SUSPICIOUS_RECRUITER, PAYMENT, ANNOUNCEMENT, HARASSMENT, ACCOUNT }
    public enum Priority { NORMAL, HIGH, URGENT }
    public enum PaymentState { NOT_INITIATED, PENDING, SUCCESSFUL, FAILED, CANCELLED, REFUND_PENDING, REFUNDED }
    public record Review(@NotBlank @Size(max=1000) String reason, @Size(max=72) String password) {}
    public record CaseReview(@NotNull CaseState state, @NotBlank @Size(max=1000) String reason, @Size(max=72) String password) {}
    public record CaseData(@NotNull @Size(max=30) Map<String,String> fields) {}
    public record CheckEdit(@NotNull CheckState status, @Size(max=1000) String notes) {}
    public record DocumentEdit(@NotNull FileState status, @Size(max=1000) String notes) {}
    public record Appointment(@NotNull @Future Instant startsAt, @NotBlank @Size(max=500) String meetingUrl,
                               @Size(max=1000) String notes) {}
    public record AppointmentReply(@Pattern(regexp="ACCEPTED|RESCHEDULE_REQUESTED|COMPLETED|CANCELLED") @NotBlank String state,
                                    @Size(max=1000) String notes) {}
    public record Report(@NotNull Category category, @NotBlank @Size(max=140) String subject,
                         @NotBlank @Size(max=3000) String description, @Size(max=250) String targetReference,
                         MultipartFile evidence) {}
    public record Resolve(@NotNull ComplaintState status, @NotNull Priority priority, @NotBlank @Size(max=1000) String reason) {}
    public record Message(@NotNull @Positive Long recipient, @NotBlank @Size(max=140) String subject,
                          @NotBlank @Size(max=3000) String body, MultipartFile attachment) {}
    public record Preference(@NotBlank @Size(max=100) String name, @Size(max=32) String phone,
                             @NotBlank @Pattern(regexp="DARK|LIGHT") String theme, @NotNull Boolean notifyEnabled) {}
    public record Platform(@NotNull @Min(0) @Max(10000000) Integer feeMinor, @NotBlank @Email @Size(max=254) String supportEmail,
                           @NotNull @Min(1) @Max(3650) Integer retentionDays, @NotBlank @Size(max=72) String password) {}
    public record PaymentReview(@NotNull PaymentState state, @NotBlank @Size(max=1000) String reason,
                                 @NotBlank @Size(max=72) String password) {}
}
