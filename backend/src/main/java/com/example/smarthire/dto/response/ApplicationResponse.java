package com.example.smarthire.dto.response;

import java.time.LocalDateTime;

/**
 * One application as seen by a party to it.
 *
 * <p>The candidate sees their own row; the owning recruiter sees the
 * applicant's summary — name, skills, experience, location and CV link —
 * which is what makes shortlisting possible at all. Both audiences only ever
 * reach rows they are party to (see {@code ApplicationController}), so no
 * extra field here widens access; the entity itself is never serialised.</p>
 */
public class ApplicationResponse {
    private Long id;
    /** Added so clients can identify the job without matching on title. */
    private Long jobId;
    private String jobTitle;
    private String status;
    private Integer matchScore;
    private LocalDateTime appliedAt;

    /* ---- applicant summary (visible to the candidate and the job owner) ---- */
    private String candidateName;
    private String candidateSkills;
    private Integer candidateExperienceYears;
    private String candidateLocation;
    private String resumeLink;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getJobId() { return jobId; }
    public void setJobId(Long jobId) { this.jobId = jobId; }
    public String getJobTitle() { return jobTitle; }
    public void setJobTitle(String jobTitle) { this.jobTitle = jobTitle; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getMatchScore() { return matchScore; }
    public void setMatchScore(Integer matchScore) { this.matchScore = matchScore; }
    public LocalDateTime getAppliedAt() { return appliedAt; }
    public void setAppliedAt(LocalDateTime appliedAt) { this.appliedAt = appliedAt; }
    public String getCandidateName() { return candidateName; }
    public void setCandidateName(String candidateName) { this.candidateName = candidateName; }
    public String getCandidateSkills() { return candidateSkills; }
    public void setCandidateSkills(String candidateSkills) { this.candidateSkills = candidateSkills; }
    public Integer getCandidateExperienceYears() { return candidateExperienceYears; }
    public void setCandidateExperienceYears(Integer candidateExperienceYears) {
        this.candidateExperienceYears = candidateExperienceYears;
    }
    public String getCandidateLocation() { return candidateLocation; }
    public void setCandidateLocation(String candidateLocation) { this.candidateLocation = candidateLocation; }
    public String getResumeLink() { return resumeLink; }
    public void setResumeLink(String resumeLink) { this.resumeLink = resumeLink; }
}
