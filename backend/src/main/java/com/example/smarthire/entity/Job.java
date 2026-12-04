package com.example.smarthire.entity;

import com.example.smarthire.enums.JobStatus;
import com.example.smarthire.enums.WorkMode;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * A job posting.
 *
 * <p>Indexes are declared here rather than added by hand in MySQL: they are
 * part of the schema, they travel with the entity, and {@code ddl-auto}
 * applies them. The composite {@code (status, created_at)} pair serves the
 * hot query — "newest published jobs" — which is what the public listing,
 * search and the candidate dashboard all run.</p>
 */
@Entity
@Table(name = "jobs",
       uniqueConstraints = @UniqueConstraint(columnNames = {"title", "recruiter_id"}),
       indexes = {
           @Index(name = "idx_jobs_status_created", columnList = "status, created_at"),
           @Index(name = "idx_jobs_location", columnList = "location"),
           @Index(name = "idx_jobs_recruiter", columnList = "recruiter_id")
       })
@Getter
@Setter
public class Job {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "recruiter_id", nullable = false)
    @BatchSize(size = 50)
    private RecruiterProfile recruiter;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    /** Comma-separated skills the posting asks for. */
    private String requiredSkills;

    /**
     * Normalised form of {@link #requiredSkills}, one row per skill.
     *
     * <p>Named {@code skillSet} to keep {@code requiredSkills} as the display
     * value every existing reader expects. See
     * {@link com.example.smarthire.entity.CandidateProfile#getSkillSet()} for
     * why the pair exists at all.</p>
     */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "job_skills",
            joinColumns = @JoinColumn(name = "job_id", nullable = false),
            inverseJoinColumns = @JoinColumn(name = "skill_id", nullable = false))
    @BatchSize(size = 50)
    private Set<Skill> skillSet = new LinkedHashSet<>();

    private Integer experienceRequired;

    private String location;

    /**
     * Display salary, free text ({@code "20-30 LPA"}). Kept as the source of
     * truth for the UI and parsed by {@code SalaryRange} for scoring, so a
     * recruiter who never fills in a structured field still gets matched.
     */
    private String salaryRange;

    /** Where the work happens; {@code null} means unspecified. */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "work_mode", length = 64)
    private WorkMode workMode;

    /** VARCHAR, not a native ENUM — see {@link Application#status}. */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private JobStatus status = JobStatus.DRAFT;

    private LocalDateTime createdAt = LocalDateTime.now();
}
