package edu.cdgi.careerconnect.entity;

import jakarta.persistence.*;

@Entity
@Table(name="student_skills")
public class Skill extends ProfileItem {
    @Column(nullable=false, length=100)
    public String level;
    
}
