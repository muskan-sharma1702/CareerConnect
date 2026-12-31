package edu.cdgi.careerconnect.entity;

import jakarta.persistence.*;

@Entity
@Table(name="student_education")
public class Education extends ProfileItem {
    @Column(nullable=false, length=160)
    public String institution;
    public Integer graduationYear;
}
