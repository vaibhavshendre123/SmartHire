package com.example.smarthire.dto.response;

import com.example.smarthire.enums.WorkMode;

import java.math.BigDecimal;

/**
 * Candidate profile as returned to its owner.
 *
 * <p>Contains only the caller's own data — there is deliberately no
 * {@code email} or role here, and no endpoint returns another candidate's
 * profile.</p>
 */
public class CandidateProfileResponse {
    private Long id;
    private String fullName;
    private String skills;
    private Integer experienceYears;
    private String resumeLink;
    private String location;
    private WorkMode preferredWorkMode;
    private BigDecimal expectedSalaryMin;
    private BigDecimal expectedSalaryMax;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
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
}
