package edu.cdgi.careerconnect.entity;

import jakarta.persistence.*;

@MappedSuperclass
public abstract class ProfileItem extends TrackedEntity {
    @ManyToOne(optional=false)
    @JoinColumn(name="student_id")
    public Student student;

    @Column(nullable=false, length=160)
    public String title;
}
