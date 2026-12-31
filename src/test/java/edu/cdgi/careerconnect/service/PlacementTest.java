package edu.cdgi.careerconnect.service;

import edu.cdgi.careerconnect.dto.Api.Decision;
import edu.cdgi.careerconnect.entity.Job;
import edu.cdgi.careerconnect.entity.Student;
import edu.cdgi.careerconnect.entity.Types.*;
import edu.cdgi.careerconnect.repository.*;
import java.time.*;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class PlacementTest {
    private final JobRepository jobs = mock(JobRepository.class);
    private final JobApplicationRepository applications = mock(JobApplicationRepository.class);
    private final Profiles profiles = mock(Profiles.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-11T21:00:00Z"), ZoneId.of("Asia/Kolkata"));
    private final Placement placement = new Placement(jobs, applications, mock(AccountRepository.class), profiles, clock);
    private final Job job = new Job();

    @BeforeEach
    void setup() {
        Student student = new Student();
        student.id = 7L;
        job.id = 4L;
        job.approval = Approval.APPROVED;
        job.deadline = LocalDate.now(clock);
        when(profiles.student("student@example.test")).thenReturn(student);
        when(jobs.lockById(job.id)).thenReturn(Optional.of(job));
        when(jobs.publishable(job.id)).thenReturn(true);
    }

    @Test
    void deadlineIsInclusiveInPlacementTimeZone() {
        assertThat(job.availability(LocalDate.now(clock))).isEqualTo(Availability.OPEN);
        assertThat(job.availability(LocalDate.now(clock).plusDays(1))).isEqualTo(Availability.EXPIRED);
    }

    @Test
    void closureIsIndependentOfApproval() {
        job.approval = Approval.PENDING;
        var result = placement.closeJob(null, job.id);
        assertThat(result.availability()).isEqualTo(Availability.CLOSED);
        assertThat(result.approval()).isEqualTo(Approval.PENDING);
    }

    @Test
    void rejectsUnapprovedClosedAndExpiredApplications() {
        job.approval = Approval.PENDING;
        assertApplicationConflict();
        job.approval = Approval.REJECTED;
        assertApplicationConflict();
        job.approval = Approval.APPROVED;
        job.closed = true;
        assertApplicationConflict();
        job.closed = false;
        job.deadline = LocalDate.now(clock).minusDays(1);
        assertApplicationConflict();
        verifyNoInteractions(applications);
    }

    @Test
    void rejectsDuplicateApplicationsBeforeInsert() {
        when(applications.existsByStudentIdAndJobId(7, job.id)).thenReturn(true);
        assertThatThrownBy(() -> placement.apply("student@example.test", job.id))
            .isInstanceOf(ResponseStatusException.class).hasMessageContaining("already applied");
        verify(applications, never()).saveAndFlush(any());
    }

    @Test
    void rejectsApprovalAfterTheDeadline() {
        job.approval = Approval.PENDING;
        job.deadline = LocalDate.now(clock).minusDays(1);
        assertThatThrownBy(() -> placement.reviewJob(job.id, new Decision(Approval.APPROVED, null)))
            .isInstanceOf(ResponseStatusException.class).hasMessageContaining("deadline");
        assertThat(job.approval).isEqualTo(Approval.PENDING);
    }

    private void assertApplicationConflict() {
        assertThatThrownBy(() -> placement.apply("student@example.test", job.id))
            .isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
    }
}
