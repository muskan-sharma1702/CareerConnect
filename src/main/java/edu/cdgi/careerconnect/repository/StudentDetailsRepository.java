package edu.cdgi.careerconnect.repository;

import edu.cdgi.careerconnect.entity.StudentDetails;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentDetailsRepository extends JpaRepository<StudentDetails, Long> {}
