package edu.cdgi.careerconnect.entity;

import jakarta.persistence.*;

@Entity
@Table(name="student_certifications")
public class Certification extends ProfileItem {
    @Column(nullable=false, length=160)
    public String issuer;
    public Integer credentialYear;
}
