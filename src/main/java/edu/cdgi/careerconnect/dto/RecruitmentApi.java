package edu.cdgi.careerconnect.dto;

import edu.cdgi.careerconnect.entity.Types.Approval;
import jakarta.validation.constraints.*;
import java.time.Instant;
import org.springframework.web.multipart.MultipartFile;

public final class RecruitmentApi {
    private RecruitmentApi() {}
    public enum Source { CAREERCONNECT, CAMPUS, LINKEDIN, SOCIAL, COMPANY, DIRECT, OTHER, UNKNOWN }
    public enum InterviewMode { ONLINE, OFFLINE }
    public enum PostCategory { HIRING, WALK_IN, INTERNSHIP, COMPANY_UPDATE, CANDIDATE_NOTICE }
    public record InterviewEdit(@NotNull @Future Instant startsAt, @NotNull InterviewMode mode,
                                @NotBlank @Size(max=500) String venue) {}
    public record MessageEdit(@NotBlank @Size(max=2500) String body) {}
    public record PostEdit(@NotBlank @Size(max=140) String title, @NotBlank @Size(max=5000) String content,
                           @NotNull PostCategory category, MultipartFile image) {}
    public record Review(@NotNull Approval decision, @Size(max=500) String note) {}
    public record Settings(@Size(max=32) String phone, @NotNull Boolean notifyEnabled) {}
    public record Problem(@NotBlank @Size(max=140) String subject, @NotBlank @Size(max=3000) String body) {}
    public record SupportResponse(@NotBlank @Size(max=3000) String response) {}
}
