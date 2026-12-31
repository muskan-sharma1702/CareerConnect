package edu.cdgi.careerconnect.entity;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name="student_documents")
public class StudentDocument extends TrackedEntity {
    @Column(nullable=false)
    public Long studentId;

    @Column(nullable=false, length=40)
    public String slot;

    public Long certificationId;
    public LocalDate issueDate;

    @Column(length=160)
    public String filename;

    @Column(length=50)
    public String mediaType;

    @Column(columnDefinition="mediumblob")
    public byte[] content;
}
