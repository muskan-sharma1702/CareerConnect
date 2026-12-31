package edu.cdgi.careerconnect.entity;

import jakarta.persistence.*;
import edu.cdgi.careerconnect.entity.Types.*;

@Entity
@Table(name="job_applications", uniqueConstraints=@UniqueConstraint(columnNames={"student_id","job_id"}))
public class JobApplication extends TrackedEntity {
    @ManyToOne(optional=false) @JoinColumn(name="student_id") public Student student;
    @ManyToOne(optional=false) @JoinColumn(name="job_id") public Job job;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=24) public Stage stage = Stage.APPLIED;
}
