package edu.cdgi.careerconnect.repository;

import edu.cdgi.careerconnect.entity.Job;
import edu.cdgi.careerconnect.entity.Types.*;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobRepository extends JpaRepository<Job, Long> {
    String PUBLISHABLE = """
        j.recruiter.account.enabled = true and exists (select v.id from RecruiterVerification v
             where v.recruiterId = j.recruiter.id and v.companyName = j.recruiter.companyName and v.status = 'VERIFIED')
        """;

    @Query("select j from Job j where j.approval = :approval and j.closed = false and j.deadline >= :today and "
        + PUBLISHABLE + " order by j.deadline asc,j.id asc")
    List<Job> findByApprovalAndClosedFalseAndDeadlineGreaterThanEqualOrderByDeadlineAscIdAsc(Approval approval, LocalDate today);
    List<Job> findByRecruiterIdOrderByCreatedAtDesc(long recruiterId);
    List<Job> findAllByOrderByCreatedAtDesc();
    long countByApproval(Approval approval);
    @Query("select count(j) from Job j where j.approval = :approval and j.closed = false and j.deadline >= :today and " + PUBLISHABLE)
    long countByApprovalAndClosedFalseAndDeadlineGreaterThanEqual(Approval approval, LocalDate today);

    @Query("select count(j) > 0 from Job j where j.id = :id and " + PUBLISHABLE)
    boolean publishable(long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select j from Job j where j.id = :id")
    Optional<Job> lockById(long id);

    @Query("""
        select j from Job j
        where j.approval = :approval and j.closed = false and j.deadline >= :today
        and lower(j.title) like :title escape '!'
        and lower(j.companyName) like :company escape '!'
        and lower(j.location) like :location escape '!'
        and lower(j.skills) like :skills escape '!'
        and (:employment is null or j.employment = :employment)
        and
        """ + PUBLISHABLE + " order by j.createdAt desc")
    List<Job> discover(Approval approval, LocalDate today, String title, String company,
                       String location, String skills, Employment employment, Pageable page);
}
