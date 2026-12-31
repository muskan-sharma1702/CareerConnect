package edu.cdgi.careerconnect.entity;

import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@MappedSuperclass
public abstract class TrackedEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @CreationTimestamp @Column(nullable = false, updatable = false)
    public Instant createdAt;

    @UpdateTimestamp @Column(nullable = false)
    public Instant updatedAt;
}
