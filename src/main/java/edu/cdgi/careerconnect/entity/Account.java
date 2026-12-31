package edu.cdgi.careerconnect.entity;

import jakarta.persistence.*;
import edu.cdgi.careerconnect.entity.Types.*;

@Entity
@Table(name="accounts")
public class Account extends TrackedEntity {
    @Column(nullable=false, length=100) public String name;
    @Column(nullable=false, unique=true, length=254) public String email;
    @Column(nullable=false, length=60) public String passwordHash;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=16) public Role role;
    @Column(nullable=false) public boolean enabled = true;
}
