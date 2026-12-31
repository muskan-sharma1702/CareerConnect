package edu.cdgi.careerconnect.entity;

import jakarta.persistence.*;

@Entity
@Table(name="recruiters")
public class Recruiter extends TrackedEntity {
    @OneToOne(optional=false) @JoinColumn(name="account_id", unique=true) public Account account;
    @Column(nullable=false, length=140) public String companyName;
    @Column(length=120) public String location;
    @Column(length=255) public String website;
    @Column(length=2000) public String description;
}
