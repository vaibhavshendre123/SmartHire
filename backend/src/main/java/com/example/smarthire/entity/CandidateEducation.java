package com.example.smarthire.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * One line of a candidate's education history.
 *
 * <p>Owned by exactly one profile — hence {@code ON DELETE CASCADE} in V6 —
 * and deliberately free of anything the candidate would have to look up: a
 * degree, an institution, and years. This is onboarding data collected to
 * improve matching, not a credentials ledger, and treating it as the latter
 * would mean asking a fresh graduate for a transcript nobody will read.</p>
 */
@Entity
@Table(name = "candidate_education",
       indexes = @Index(name = "idx_candidate_education_candidate", columnList = "candidate_id"))
@Getter
@Setter
public class CandidateEducation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "candidate_id", nullable = false)
    private CandidateProfile candidate;

    @Column(nullable = false, length = 120)
    private String degree;

    @Column(nullable = false, length = 200)
    private String institution;

    @Column(length = 160)
    private String fieldOfStudy;

    /** Null when the candidate does not remember or never attended. */
    private Integer startYear;

    /** Null means "still studying" — see V6. */
    private Integer endYear;

    @Column(length = 60)
    private String grade;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
