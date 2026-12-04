package com.example.smarthire.dto.response;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Everything the onboarding wizard needs, in one call.
 *
 * <h2>Why one endpoint rather than the frontend inferring state</h2>
 *
 * <p>The alternative is the frontend calling four endpoints, treating 404 as
 * "not filled in yet", and combining the answers. That works until one of
 * them is down or returns a different error for a different reason — and then
 * the wizard silently reports a step as incomplete that is actually complete,
 * which is the bug that makes a user re-enter what they already typed.</p>
 *
 * <p>Here the server owns the decision, the wizard renders whatever it says,
 * and "have I done this step?" has exactly one definition: the one in
 * {@code OnboardingService}.</p>
 *
 * <h2>Interpreting the flags</h2>
 *
 * <pre>
 *   required=false        recruiter: no wizard, do not redirect (yet)
 *   completed || skipped  candidate who has made their choice: no redirect
 *   both false            never asked: redirect to the wizard
 * </pre>
 */
public class OnboardingStatusResponse {

    /** CANDIDATE or RECRUITER. */
    private String role;

    /** False for roles with no wizard in this phase. */
    private boolean required;

    private boolean completed;
    private boolean skipped;

    /** True when the candidate clicked through every step. */
    private boolean personal;

    /** True when a non-empty skills list exists (they are required by apply). */
    private boolean skills;

    /** True when either an uploaded file or a hosted link is present. */
    private boolean resume;

    private boolean education;
    private boolean experience;

    private List<EducationResponse> educationEntries = List.of();
    private List<ExperienceResponse> experienceEntries = List.of();

    private LocalDateTime completedAt;
    private LocalDateTime skippedAt;

    /**
     * True when the wizard should be shown — the single predicate the login
     * redirect and the route guard both use.
     */
    public boolean isPending() {
        return required && !completed && !skipped;
    }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public boolean isRequired() { return required; }
    public void setRequired(boolean required) { this.required = required; }
    public boolean isCompleted() { return completed; }
    public void setCompleted(boolean completed) { this.completed = completed; }
    public boolean isSkipped() { return skipped; }
    public void setSkipped(boolean skipped) { this.skipped = skipped; }
    public boolean isPersonal() { return personal; }
    public void setPersonal(boolean personal) { this.personal = personal; }
    public boolean isSkills() { return skills; }
    public void setSkills(boolean skills) { this.skills = skills; }
    public boolean isResume() { return resume; }
    public void setResume(boolean resume) { this.resume = resume; }
    public boolean isEducation() { return education; }
    public void setEducation(boolean education) { this.education = education; }
    public boolean isExperience() { return experience; }
    public void setExperience(boolean experience) { this.experience = experience; }
    public List<EducationResponse> getEducationEntries() { return educationEntries; }
    public void setEducationEntries(List<EducationResponse> educationEntries) { this.educationEntries = educationEntries; }
    public List<ExperienceResponse> getExperienceEntries() { return experienceEntries; }
    public void setExperienceEntries(List<ExperienceResponse> experienceEntries) { this.experienceEntries = experienceEntries; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }
    public LocalDateTime getSkippedAt() { return skippedAt; }
    public void setSkippedAt(LocalDateTime skippedAt) { this.skippedAt = skippedAt; }
}
