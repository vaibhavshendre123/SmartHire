package com.example.smarthire.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/**
 * One place a company operates from.
 *
 * <p>The headquarters is a flag rather than a separate table or a nullable
 * role column, because "where is this company based" is the single most
 * common question a candidate asks and it should be one row away — while
 * still allowing the branches that a multi-city company actually has.</p>
 */
@Entity
@Table(name = "company_locations",
       indexes = @Index(name = "idx_company_locations_company", columnList = "company_id"))
@Getter
@Setter
public class CompanyLocation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    @Column(nullable = false, length = 160)
    private String city;

    @Column(length = 160)
    private String state;

    @Column(nullable = false, length = 120)
    private String country;

    @Column(name = "is_headquarters", nullable = false)
    private boolean headQuarters;
}
