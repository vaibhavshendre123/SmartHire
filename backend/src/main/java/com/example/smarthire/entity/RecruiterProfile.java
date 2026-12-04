package com.example.smarthire.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "recruiter_profiles")
@Getter
@Setter
public class RecruiterProfile {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne
    @JoinColumn(name = "user_id", unique = true)
    private User user;

    private String companyName;

    private String designation;

    /**
     * The hiring organization this recruiter belongs to.
     *
     * <p>{@code ON DELETE SET NULL} rather than CASCADE: deleting a company
     * must not delete the recruiters who work there. Losing a company row
     * should cost the organization its profile, not cost people their
     * accounts.</p>
     *
     * <p>Nullable, and a null here means exactly what the verification ladder
     * calls UNVERIFIED — this recruiter is a company of one. {@code companyName}
     * above stays as the display fallback for that case, so nothing that
     * renders today breaks while companies are rolled out.</p>
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "company_id")
    private Company company;

    private LocalDateTime createdAt = LocalDateTime.now();
}