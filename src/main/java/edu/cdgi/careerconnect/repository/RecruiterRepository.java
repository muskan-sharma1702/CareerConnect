package edu.cdgi.careerconnect.repository;

import edu.cdgi.careerconnect.entity.Recruiter;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecruiterRepository extends JpaRepository<Recruiter, Long> {
    Optional<Recruiter> findByAccountEmail(String email);
}
