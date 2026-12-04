package com.example.smarthire.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;

/**
 * One company-verification code, sent to a company email address.
 *
 * <p>See {@code V8__company_verification.sql} for why the code is hashed and
 * why attempts are counted. The short version: this table is the only thing
 * standing between "typed a domain" and "proved control of a mailbox", so it
 * is written on the assumption that it will one day be readable by someone
 * who should not have it.</p>
 */
@Entity
@Table(name = "company_verification_codes",
       indexes = {
           @Index(name = "idx_verification_company_created",
                  columnList = "company_id, created_at"),
           @Index(name = "idx_verification_company_unverified",
                  columnList = "company_id, verified_at")
       })
@Getter
@Setter
public class CompanyVerificationCode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    /** SHA-256, hex encoded. Never the code itself. */
    @Column(name = "code_hash", nullable = false, length = 64)
    private String codeHash;

    @Column(name = "sent_to", nullable = false, length = 255)
    private String sentTo;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(nullable = false)
    private Integer attempts = 0;

    /** Null until this code is used successfully. */
    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    private static final SecureRandom RANDOM = new SecureRandom();

    public CompanyVerificationCode() {
    }

    public CompanyVerificationCode(Company company, String codeHash,
                                   String sentTo, LocalDateTime expiresAt) {
        this.company = company;
        this.codeHash = codeHash;
        this.sentTo = sentTo;
        this.expiresAt = expiresAt;
    }

    /**
     * A six-digit code.
     *
     * <p>{@link SecureRandom}, not {@code Random} — the latter is seeded from
     * the clock and is predictable enough that guessing a code becomes
     * guessing a timestamp. Six digits is the shortest thing a person can
     * type from an email without making a mistake, which is why the attempt
     * budget exists to compensate rather than the other way round.</p>
     */
    public static String generateCode() {
        return String.format("%06d", RANDOM.nextInt(1_000_000));
    }

    /** SHA-256, hex encoded. */
    public static String hash(String code) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(code.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException impossible) {
            // SHA-256 is mandated by the platform. If it is missing the JVM is
            // not the one we are running tests on.
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    /** True when this code may still be spent. */
    public boolean isUsable() {
        return verifiedAt == null && expiresAt.isAfter(LocalDateTime.now());
    }
}
