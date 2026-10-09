package com.example.smarthire.dto.request;

import com.example.smarthire.enums.WorkMode;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.URL;

import java.math.BigDecimal;

/**
 * Candidate profile payload.
 *
 * <p>The three original fields stay required — the completed frontend sends
 * exactly them. The rest are optional enrichment: they feed the matching
 * engine, and a candidate who leaves them blank loses those components from
 * their score rather than failing validation.</p>
 */
public class CandidateProfileRequest {

    @jakarta.validation.constraints.NotBlank(message = "fullName is required")
    @Size(max = 120, message = "fullName must be at most 120 characters")
    private String fullName;

    @jakarta.validation.constraints.NotBlank(message = "skills is required")
    @Size(max = 500, message = "skills must be at most 500 characters")
    private String skills;

    @jakarta.validation.constraints.Min(value = 0, message = "experienceYears must be 0 or more")
    @jakarta.validation.constraints.Max(value = 60, message = "experienceYears must be 60 or less")
    private Integer experienceYears;

    /**
     * Optional link to a hosted CV.
     *
     * <p>Validated server-side. Previously only the browser checked this
     * field, so a direct API call could store {@code javascript:alert(1)} or
     * {@code data:text/html,...} and have it rendered as a link to whoever
     * views the profile.</p>
     *
     * <p>{@code @URL} guarantees it parses as a URL; the pattern guarantees
     * the scheme is http/https so exotic schemes are rejected before a human
     * ever clicks the link.</p>
     */
    @URL(message = "resumeLink must be a valid URL")
    @Pattern(regexp = "https?://.+", message = "resumeLink must start with http:// or https://")
    @Size(max = 300, message = "resumeLink must be at most 300 characters")
    private String resumeLink;

    @Size(max = 160, message = "location must be at most 160 characters")
    private String location;

    private WorkMode preferredWorkMode;

    @DecimalMin(value = "0", message = "expectedSalaryMin must be 0 or more")
    @DecimalMax(value = "10000", message = "expectedSalaryMin must be 10000 or less")
    private BigDecimal expectedSalaryMin;

    @DecimalMin(value = "0", message = "expectedSalaryMax must be 0 or more")
    @DecimalMax(value = "10000", message = "expectedSalaryMax must be 10000 or less")
    private BigDecimal expectedSalaryMax;

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getSkills() { return skills; }
    public void setSkills(String skills) { this.skills = skills; }
    public Integer getExperienceYears() { return experienceYears; }
    public void setExperienceYears(Integer experienceYears) { this.experienceYears = experienceYears; }
    public String getResumeLink() { return resumeLink; }
    public void setResumeLink(String resumeLink) { this.resumeLink = resumeLink; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public WorkMode getPreferredWorkMode() { return preferredWorkMode; }
    public void setPreferredWorkMode(WorkMode preferredWorkMode) { this.preferredWorkMode = preferredWorkMode; }
    public BigDecimal getExpectedSalaryMin() { return expectedSalaryMin; }
    public void setExpectedSalaryMin(BigDecimal expectedSalaryMin) { this.expectedSalaryMin = expectedSalaryMin; }
    public BigDecimal getExpectedSalaryMax() { return expectedSalaryMax; }
    public void setExpectedSalaryMax(BigDecimal expectedSalaryMax) { this.expectedSalaryMax = expectedSalaryMax; }

    /**
     * Guards the band itself: {@code max} below {@code min} is a typo, not a
     * preference, and would otherwise silently invert every salary score.
     */
    @jakarta.validation.constraints.AssertTrue(message = "expectedSalaryMax must be greater than or equal to expectedSalaryMin")
    public boolean isSalaryBandConsistent() {
        if (expectedSalaryMin == null || expectedSalaryMax == null) {
            return true;
        }
        return expectedSalaryMax.compareTo(expectedSalaryMin) >= 0;
    }
}
