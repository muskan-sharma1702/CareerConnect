package edu.cdgi.careerconnect.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name="recruiter_verifications")
public class RecruiterVerification {
    @Id Long id;
    Long recruiterId;
    String companyName;
    String status;
}
