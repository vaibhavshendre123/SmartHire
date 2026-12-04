package com.example.smarthire.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.hibernate.validator.constraints.URL;

import java.util.ArrayList;
import java.util.List;

/**
 * Structured company details, collected instead of a single free-text name.
 *
 * <p>The fields here are the ones that make a company checkable rather than
 * merely claimable: a legal name, a registration identifier, a domain to
 * reach it at, where it operates, and what it does. Every one of them is
 * something a reviewer can cross-check, and collectively they are what the
 * verification ladder grades.</p>
 *
 * <p>Only the two names are required. Requiring a registration number up
 * front would turn away small companies and individuals who hire legitimately
 * without one — they can still be reached at DOMAIN_VERIFIED, which is
 * proved by email rather than paperwork.</p>
 */
public class CompanyRequest {

    @NotBlank(message = "legalName is required")
    @Size(max = 200, message = "legalName must be at most 200 characters")
    private String legalName;

    @NotBlank(message = "displayName is required")
    @Size(max = 200, message = "displayName must be at most 200 characters")
    private String displayName;

    /**
     * Optional, but the scheme is enforced when present: a value like
     * {@code javascript:alert(1)} is a script, not a website, and this string
     * is rendered as a link wherever the company is shown.
     */
    @URL(message = "website must be a valid URL")
    @Pattern(regexp = "https?://.+", message = "website must start with http:// or https://")
    @Size(max = 300, message = "website must be at most 300 characters")
    private String website;

    @Size(max = 120, message = "industry must be at most 120 characters")
    private String industry;

    /** SOLO | SMALL | MEDIUM | LARGE | ENTERPRISE — validated as a set. */
    @Pattern(regexp = "SOLO|SMALL|MEDIUM|LARGE|ENTERPRISE",
             message = "employeeCountBand must be one of SOLO, SMALL, MEDIUM, LARGE, ENTERPRISE")
    private String employeeCountBand;

    @Min(value = 1800, message = "foundedYear must be 1800 or later")
    @Max(value = 2200, message = "foundedYear must be 2200 or earlier")
    private Integer foundedYear;

    @Size(max = 2000, message = "about must be at most 2000 characters")
    private String about;

    @Size(max = 64, message = "registrationNumber must be at most 64 characters")
    private String registrationNumber;

    /**
     * Free text, not {@code @Email}: the point of this field is that a
     * verification code goes to it, and an address that is not perfectly
     * formed by RFC standards still receives mail at plenty of real
     * companies. It is proved by delivery, which is a far stronger check
     * than a regular expression.
     */
    @Size(max = 255, message = "verificationEmail must be at most 255 characters")
    private String verificationEmail;

    @Valid
    @Size(max = 20, message = "at most 20 locations are allowed")
    private List<Location> locations = new ArrayList<>();

    @Size(max = 30, message = "at most 30 services are allowed")
    private List<String> services = new ArrayList<>();

    /** A single office. Records rather than a nested class to stay terse. */
    public record Location(
            @NotBlank(message = "location city is required")
            @Size(max = 160) String city,

            @Size(max = 160) String state,

            @NotBlank(message = "location country is required")
            @Size(max = 120) String country,

            boolean headQuarters) {}

    public String getLegalName() { return legalName; }
    public void setLegalName(String legalName) { this.legalName = legalName; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getWebsite() { return website; }
    public void setWebsite(String website) { this.website = website; }
    public String getIndustry() { return industry; }
    public void setIndustry(String industry) { this.industry = industry; }
    public String getEmployeeCountBand() { return employeeCountBand; }
    public void setEmployeeCountBand(String employeeCountBand) { this.employeeCountBand = employeeCountBand; }
    public Integer getFoundedYear() { return foundedYear; }
    public void setFoundedYear(Integer foundedYear) { this.foundedYear = foundedYear; }
    public String getAbout() { return about; }
    public void setAbout(String about) { this.about = about; }
    public String getRegistrationNumber() { return registrationNumber; }
    public void setRegistrationNumber(String registrationNumber) { this.registrationNumber = registrationNumber; }
    public String getVerificationEmail() { return verificationEmail; }
    public void setVerificationEmail(String verificationEmail) { this.verificationEmail = verificationEmail; }
    public List<Location> getLocations() { return locations; }
    public void setLocations(List<Location> locations) { this.locations = locations; }
    public List<String> getServices() { return services; }
    public void setServices(List<String> services) { this.services = services; }
}
