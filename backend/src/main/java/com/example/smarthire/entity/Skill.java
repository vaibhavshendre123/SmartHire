package com.example.smarthire.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/**
 * One canonical skill — the vocabulary the matcher and the UI draw from.
 *
 * <p>Two columns carry two different jobs:</p>
 *
 * <ul>
 *   <li>{@code name} — what a human is shown, so the UI can display
 *       "Spring Boot" rather than the key.</li>
 *   <li>{@code normalised} — the comparison key, unique-constrained. This is
 *       the whole point of the table: it is what makes "Java", "java" and
 *       "JAVA" one row instead of three, and it is enforced by the database
 *       rather than by a {@code lower()} call in Java that every new code
 *       path has to remember to make.</li>
 * </ul>
 *
 * <p>The key is derived, never accepted from a client — see
 * {@link com.example.smarthire.util.SkillNormalizer}.</p>
 */
@Entity
@Table(name = "skills",
       uniqueConstraints = @UniqueConstraint(columnNames = {"normalised"}))
@Getter
@Setter
public class Skill {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Human-readable form, e.g. {@code "Spring Boot"}. */
    @Column(nullable = false, length = 120)
    private String name;

    /** Canonical comparison key, e.g. {@code "spring boot"}. Unique. */
    @Column(nullable = false, length = 120)
    private String normalised;

    private LocalDateTime createdAt = LocalDateTime.now();
}
