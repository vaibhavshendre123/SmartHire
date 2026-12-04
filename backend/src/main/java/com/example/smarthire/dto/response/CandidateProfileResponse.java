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

    /*
     * An uploaded CV. Null when none has been uploaded — the UI treats an
     * absent resumeFileName as "no file" rather than showing an empty row.
     *
     * The server-side stored name is intentionally absent: it is a path
     * component on disk and callers reach the bytes through the download
     * endpoint, which re-checks ownership, so leaking it would only widen
     * what an attacker has to work with.
     */
    private String resumeFileName;
    private Long resumeSizeBytes;
    private java.time.LocalDateTime resumeUploadedAt;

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
    public String getResumeFileName() { return resumeFileName; }
    public void setResumeFileName(String resumeFileName) { this.resumeFileName = resumeFileName; }
    public Long getResumeSizeBytes() { return resumeSizeBytes; }
    public void setResumeSizeBytes(Long resumeSizeBytes) { this.resumeSizeBytes = resumeSizeBytes; }
    public java.time.LocalDateTime getResumeUploadedAt() { return resumeUploadedAt; }
    public void setResumeUploadedAt(java.time.LocalDateTime resumeUploadedAt) { this.resumeUploadedAt = resumeUploadedAt; }
}
