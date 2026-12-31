package edu.cdgi.careerconnect.entity;

import jakarta.persistence.*;

@Entity
@Table(name="student_projects")
public class Project extends ProfileItem {
    @Column(nullable=false, length=1200)
    public String description;
    
}
