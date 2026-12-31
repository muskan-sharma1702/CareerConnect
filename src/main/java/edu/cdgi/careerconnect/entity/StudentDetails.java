package edu.cdgi.careerconnect.entity;

import jakarta.persistence.*;

@Entity
@Table(name="student_details")
public class StudentDetails {
    @Id @Column(name="student_id")
    public Long studentId;

    @Column(length=500)
    public String interests;

    @Column(length=2000)
    public String experience;
}
