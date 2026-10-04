package com.example.smarthire.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.URL;

public class CandidateProfileRequest {

    @NotBlank(message = "fullName is required")
    @Size(max = 120, message = "fullName must be at most 120 characters")
    private String fullName;

    @NotBlank(message = "skills is required")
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

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getSkills() { return skills; }
    public void setSkills(String skills) { this.skills = skills; }
    public Integer getExperienceYears() { return experienceYears; }
    public void setExperienceYears(Integer experienceYears) { this.experienceYears = experienceYears; }
    public String getResumeLink() { return resumeLink; }
    public void setResumeLink(String resumeLink) { this.resumeLink = resumeLink; }
}
