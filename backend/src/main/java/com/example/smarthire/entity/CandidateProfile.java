package com.example.smarthire.entity;

import com.example.smarthire.enums.WorkMode;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * A candidate's profile — the "who" the matching engine scores.
 *
 * <p>Only {@code fullName}, {@code skills} and the identity link are
 * required; everything else is optional enrichment. Optional fields matter to
 * matching (a candidate who never said where they live simply has the
 * location component excluded from their score rather than penalised), but
 * they are never forced on the UI.</p>
 */
@Entity
@Table(name = "candidate_profiles")
@Getter
@Setter
public class CandidateProfile {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne
    @JoinColumn(name = "user_id", unique = true)
    private User user;

    private String fullName;

    /** Comma-separated skill list, e.g. {@code java, spring boot, sql}. */
    private String skills;

    private Integer experienceYears;

    /** Hosted CV link. Validated as an http(s) URL on write. */
    private String resumeLink;

    /** Where the candidate is based — one half of the location component. */
    @Column(length = 160)
    private String location;

    /** The only work arrangement the candidate will consider. */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "preferred_work_mode", length = 64)
    private WorkMode preferredWorkMode;

    /** Expected CTC lower bound, in lakhs per annum. */
    @Column(name = "expected_salary_min", precision = 8, scale = 2)
    private BigDecimal expectedSalaryMin;

    /** Expected CTC upper bound, in lakhs per annum. */
    @Column(name = "expected_salary_max", precision = 8, scale = 2)
    private BigDecimal expectedSalaryMax;

    private LocalDateTime createdAt = LocalDateTime.now();
}
