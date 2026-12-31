package edu.cdgi.careerconnect.repository;

import edu.cdgi.careerconnect.entity.Student;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentRepository extends JpaRepository<Student, Long> {
    Optional<Student> findByAccountEmail(String email);
}
