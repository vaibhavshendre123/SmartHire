package com.example.smarthire.dto.request;

import com.example.smarthire.enums.WorkMode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Job payload accepted by {@code POST /api/v1/jobs}.
 *
 * <p>Every field the completed frontend sends is here unchanged; the new
 * {@code workMode} is optional so existing clients (and the seed scripts)
 * keep working without it.</p>
 */
public class JobRequest {

    @NotBlank(message = "title is required")
    @Size(max = 160, message = "title must be at most 160 characters")
    private String title;

    @NotBlank(message = "description is required")
    @Size(max = 5000, message = "description must be at most 5000 characters")
    private String description;

    @NotBlank(message = "requiredSkills is required")
    @Size(max = 500, message = "requiredSkills must be at most 500 characters")
    private String requiredSkills;

    @jakarta.validation.constraints.Min(value = 0, message = "experienceRequired must be 0 or more")
    @jakarta.validation.constraints.Max(value = 50, message = "experienceRequired must be 50 or less")
    private Integer experienceRequired;

    @NotBlank(message = "location is required")
    @Size(max = 160, message = "location must be at most 160 characters")
    private String location;

    @Size(max = 120, message = "salaryRange must be at most 120 characters")
    private String salaryRange;

    /** Optional; {@code null} means the posting does not state one. */
    private WorkMode workMode;

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getRequiredSkills() { return requiredSkills; }
    public void setRequiredSkills(String requiredSkills) { this.requiredSkills = requiredSkills; }
    public Integer getExperienceRequired() { return experienceRequired; }
    public void setExperienceRequired(Integer experienceRequired) { this.experienceRequired = experienceRequired; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getSalaryRange() { return salaryRange; }
    public void setSalaryRange(String salaryRange) { this.salaryRange = salaryRange; }
    public WorkMode getWorkMode() { return workMode; }
    public void setWorkMode(WorkMode workMode) { this.workMode = workMode; }
}
