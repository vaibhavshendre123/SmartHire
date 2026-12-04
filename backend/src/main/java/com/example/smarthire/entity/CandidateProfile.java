package com.example.smarthire.entity;

import com.example.smarthire.enums.WorkMode;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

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

    /**
     * The normalised form of {@link #skills}, one row per skill.
     *
     * <p>Named {@code skillSet} rather than {@code skills} because the String
     * field above is the display value that every existing endpoint, DTO and
     * matcher reads — keeping both would either collide or force a rename
     * across the whole codebase for no benefit.</p>
     *
     * <p>The string column stays the source of the <i>display</i> value;
     * this collection is the source of <i>comparison</i>. They are written
     * together by {@code SkillService#syncCandidateSkills}, so they cannot
     * drift apart.</p>
     *
     * <p>{@code LAZY} on purpose: reading a profile must not drag the whole
     * vocabulary into memory, and {@code @BatchSize} keeps the N+1 bounded
     * when a page of candidates is rendered.</p>
     */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "candidate_skills",
            joinColumns = @JoinColumn(name = "candidate_id", nullable = false),
            inverseJoinColumns = @JoinColumn(name = "skill_id", nullable = false))
    @BatchSize(size = 50)
    private Set<Skill> skillSet = new LinkedHashSet<>();

    private Integer experienceYears;

    /** Hosted CV link. Validated as an http(s) URL on write. */
    private String resumeLink;

    /*
     * An uploaded CV file. See V5__resume_upload.sql for why the bytes live
     * on disk rather than in this row, and why resumeStoredName is generated
     * instead of being taken from the client's filename.
     *
     * All five columns are nullable and move together: a profile either has a
     * resume or does not, and a partially-populated set is treated as
     * "no resume" by ResumeStorageService.
     */

    /** Opaque filename on disk. Never derived from user input. */
    @Column(name = "resume_stored_name", length = 120)
    private String resumeStoredName;

    /** The name the candidate gave it, used only as the download filename. */
    @Column(name = "resume_original_name", length = 255)
    private String resumeOriginalName;

    @Column(name = "resume_content_type", length = 100)
    private String resumeContentType;

    @Column(name = "resume_size_bytes")
    private Long resumeSizeBytes;

    @Column(name = "resume_uploaded_at")
    private LocalDateTime resumeUploadedAt;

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

    /*
     * Onboarding. See V6__candidate_onboarding.sql for why this is two
     * timestamps rather than one "finished" flag: finishing and deliberately
     * skipping are different facts, and a null in both means the candidate
     * has never been asked.
     */

    private LocalDateTime onboardingCompletedAt;

    private LocalDateTime onboardingSkippedAt;

    /**
     * Education entries, newest first.
     *
     * <p>{@code orphanRemoval} rather than {@code REMOVE} on the database
     * side alone: replace-all edits (the wizard posts the whole list) work by
     * clearing this collection, and without it the rows would stay in the
     * table with a dangling owner.</p>
     */
    @OneToMany(mappedBy = "candidate", cascade = CascadeType.ALL,
               orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("startYear DESC, id DESC")
    private List<CandidateEducation> education = new ArrayList<>();

    /** Work history, most recent first. Internships are entries with type INTERNSHIP. */
    @OneToMany(mappedBy = "candidate", cascade = CascadeType.ALL,
               orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("startDate DESC, id DESC")
    private List<CandidateExperience> experiences = new ArrayList<>();
}
