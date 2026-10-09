package com.example.smarthire.entity;

import com.example.smarthire.enums.ApplicationStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/**
 * One candidate's application to one job.
 *
 * <p>The {@code (job_id, candidate_id)} unique constraint is the authoritative
 * defence against double-applying: the service checks first for a friendly
 * 409, but two simultaneous requests that both pass that check still collide
 * here and one of them fails. Application code can then report "you have
 * already applied" instead of a generic constraint error.</p>
 */
@Entity
@Table(name = "applications",
       uniqueConstraints = @UniqueConstraint(columnNames = {"job_id", "candidate_id"}),
       indexes = {
           @Index(name = "idx_applications_candidate", columnList = "candidate_id"),
           @Index(name = "idx_applications_job_status", columnList = "job_id, status"),
           @Index(name = "idx_applications_applied_at", columnList = "applied_at")
       })
@Getter
@Setter
public class Application {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "job_id", nullable = false)
    @BatchSize(size = 50)
    private Job job;

    @ManyToOne
    @JoinColumn(name = "candidate_id", nullable = false)
    @BatchSize(size = 50)
    private CandidateProfile candidate;

    /**
     * Stored as a plain string, never a MySQL {@code ENUM}. The VARCHAR is
     * pinned with {@code @JdbcTypeCode} so Hibernate stops expecting a native
     * ENUM from {@link EnumType#STRING}: without it, {@code ddl-auto=validate}
     * fails startup outright, because the migration declares this column
     * {@code VARCHAR(64)}. Both sides are load-bearing — the DDL and this
     * annotation must agree, or Hibernate either rejects the schema or
     * rewrites the column.
     */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private ApplicationStatus status = ApplicationStatus.APPLIED;

    /** Computed by {@code MatchingService} at apply time; 0–100. */
    private Integer matchScore;

    private LocalDateTime appliedAt = LocalDateTime.now();
}
