package edu.cdgi.careerconnect.entity;

import jakarta.persistence.*;

@Entity
@Table(name="students")
public class Student extends TrackedEntity {
    @OneToOne(optional=false) @JoinColumn(name="account_id", unique=true) public Account account;
    @Column(length=32) public String phone;
    @Column(length=120) public String location;
    @Column(length=120) public String qualification;
    @Column(length=1500) public String bio;
}
