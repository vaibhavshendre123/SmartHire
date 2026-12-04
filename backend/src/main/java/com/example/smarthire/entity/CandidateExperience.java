package com.example.smarthire.entity;

import com.example.smarthire.enums.ExperienceType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * One line of a candidate's work history — a job, an internship, a contract.
 *
 * <p>Internships live here rather than in a separate table: they are the same
 * fact with a different {@link ExperienceType}, and splitting them would mean
 * two tables, two endpoints and two UIs that ask identical questions. The
 * distinction is carried by the type, which is what a matcher would filter
 * on anyway.</p>
 */
@Entity
@Table(name = "candidate_experience",
       indexes = @Index(name = "idx_candidate_experience_candidate", columnList = "candidate_id"))
@Getter
@Setter
public class CandidateExperience {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "candidate_id", nullable = false)
    private CandidateProfile candidate;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(nullable = false, length = 200)
    private String company;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 64)
    private ExperienceType type;

    private LocalDate startDate;

    /** Null while {@link #isCurrent} is true. */
    private LocalDate endDate;

    /**
     * "I still work here."
     *
     * <p>Kept alongside {@code endDate} rather than being derived from it,
     * because the two are edited in different places — the flag by a checkbox,
     * the end date by a date picker — and silently clearing one when the user
     * changes the other is how a form starts to feel like it is arguing.</p>
     */
    @Column(nullable = false)
    private boolean current;

    @Column(length = 1000)
    private String description;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
