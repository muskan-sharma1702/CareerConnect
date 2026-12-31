package edu.cdgi.careerconnect.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import edu.cdgi.careerconnect.entity.Types.*;

@Entity
@Table(name="jobs")
public class Job extends TrackedEntity {
    @ManyToOne(optional=false) @JoinColumn(name="recruiter_id") public Recruiter recruiter;
    @Column(nullable=false, length=140) public String title;
    @Column(nullable=false, length=140) public String companyName;
    @Column(nullable=false, length=6000) public String description;
    @Column(nullable=false, length=1000) public String skills;
    @Column(nullable=false, length=1500) public String eligibility;
    @Column(nullable=false, length=120) public String qualification;
    @Column(nullable=false, length=120) public String location;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=20) public Employment employment;
    @Column(length=120) public String salary;
    @Column(nullable=false) public LocalDate deadline;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=16) public Approval approval = Approval.PENDING;
    @Column(nullable=false) public boolean closed;
    @Column(length=500) public String reviewNote;

    public Availability availability(LocalDate today) {
        if (closed) return Availability.CLOSED;
        return deadline.isBefore(today) ? Availability.EXPIRED : Availability.OPEN;
    }
}
