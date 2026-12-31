package edu.cdgi.careerconnect.repository;

import edu.cdgi.careerconnect.entity.JobApplication;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobApplicationRepository extends JpaRepository<JobApplication, Long> {
    boolean existsByStudentIdAndJobId(long studentId, long jobId);
    List<JobApplication> findByStudentIdOrderByCreatedAtDesc(long studentId);
    List<JobApplication> findByJobIdOrderByCreatedAtDesc(long jobId);
    List<JobApplication> findByJobRecruiterIdOrderByCreatedAtDesc(long recruiterId);
    List<JobApplication> findAllByOrderByCreatedAtDesc();
}
