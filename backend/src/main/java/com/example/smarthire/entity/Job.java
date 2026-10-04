package com.example.smarthire.entity;

import jakarta.persistence.*;
import com.example.smarthire.enums.JobStatus;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "jobs", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"title", "recruiter_id"})
})
@Getter
@Setter
public class Job {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "recruiter_id", nullable = false)
    private RecruiterProfile recruiter;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    private String requiredSkills;

    private Integer experienceRequired;

    private String location;

    private String salaryRange;

    @Enumerated(EnumType.STRING)
    private JobStatus status = JobStatus.DRAFT;

    private LocalDateTime createdAt = LocalDateTime.now();
}