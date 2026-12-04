package com.example.smarthire.entity;

import com.example.smarthire.enums.CompanyVerificationStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A hiring organization — separate from the recruiters who work for it.
 *
 * <p>See {@code V7__companies.sql} for why this is a table. In short: a
 * company is an entity that outlives any one account, and verification that
 * attaches to a person rather than to the company is worth nothing, because
 * the next recruiter from the same fake company starts fresh.</p>
 *
 * <p>{@code UNVERIFIED} is the honest default. The row exists from the moment
 * someone fills in the form; what it has <i>proved</i> is tracked separately
 * by {@link #verificationStatus}, and the two are never conflated — a company
 * row is not a verified company.</p>
 */
@Entity
@Table(name = "companies")
@Getter
@Setter
public class Company {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String legalName;

    @Column(nullable = false, length = 200)
    private String displayName;

    @Column(length = 300)
    private String website;

    @Column(length = 120)
    private String industry;

    /** Band, not headcount — see V7. */
    @Column(name = "employee_count_band", length = 32)
    private String employeeCountBand;

    private Integer foundedYear;

    @Column(length = 2000)
    private String about;

    /** Country-specific registration identifier. Free text by design. */
    @Column(length = 64)
    private String registrationNumber;

    /**
     * The mailbox a verification code is sent to. Proving control of this
     * address's domain is what moves the company to
     * {@link CompanyVerificationStatus#DOMAIN_VERIFIED}.
     */
    @Column(name = "verification_email", length = 255)
    private String verificationEmail;

    /*
     * Certificate metadata. Same five columns as the candidate resume, for
     * the same reason — the bytes live on disk (see V5), and the stored name
     * is generated rather than taken from the client's filename.
     */
    @Column(name = "cert_stored_name", length = 120)
    private String certStoredName;

    @Column(name = "cert_original_name", length = 255)
    private String certOriginalName;

    @Column(name = "cert_content_type", length = 100)
    private String certContentType;

    @Column(name = "cert_size_bytes")
    private Long certSizeBytes;

    @Column(name = "cert_uploaded_at")
    private LocalDateTime certUploadedAt;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "verification_status", nullable = false, length = 32)
    private CompanyVerificationStatus verificationStatus = CompanyVerificationStatus.UNVERIFIED;

    /** Set when a reviewer refuses the company. See V7. */
    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    /** Null until verified, and kept after a later regression to rejections. */
    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "company", cascade = CascadeType.ALL,
               orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("headQuarters DESC, id ASC")
    private List<CompanyLocation> locations = new ArrayList<>();

    @OneToMany(mappedBy = "company", cascade = CascadeType.ALL,
               orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("name ASC")
    private List<CompanyService> services = new ArrayList<>();

    /** True when the certificate file's metadata is complete enough to serve. */
    public boolean hasCertificate() {
        return certStoredName != null && !certStoredName.isBlank();
    }
}
