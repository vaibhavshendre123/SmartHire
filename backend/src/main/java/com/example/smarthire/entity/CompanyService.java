package com.example.smarthire.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/**
 * A short tag describing what a company does.
 *
 * <p>Free text rather than a controlled vocabulary. A recruiting site that
 * forces candidates and companies to pick from a fixed industry list loses
 * most of its data on day one, because the real answer is always one the list
 * authors did not anticipate — "AI infrastructure", "fintech lending",
 * "cold-chain logistics". These are stored trimmed and deduplicated on write
 * so they stay filterable without being pre-approved.</p>
 */
@Entity
@Table(name = "company_services",
       indexes = @Index(name = "idx_company_services_company", columnList = "company_id"))
@Getter
@Setter
public class CompanyService {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    @Column(nullable = false, length = 100)
    private String name;
}
