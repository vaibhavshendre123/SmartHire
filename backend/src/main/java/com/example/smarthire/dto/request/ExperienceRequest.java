package com.example.smarthire.dto.request;

import com.example.smarthire.enums.ExperienceType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * One work-history entry, as submitted by the onboarding wizard.
 *
 * <p>Covers internships and full-time roles alike — see
 * {@link ExperienceType} for why they are one table rather than two.</p>
 */
public class ExperienceRequest {

    @NotBlank(message = "title is required")
    @Size(max = 150, message = "title must be at most 150 characters")
    private String title;

    @NotBlank(message = "company is required")
    @Size(max = 200, message = "company must be at most 200 characters")
    private String company;

    @NotNull(message = "type is required")
    private ExperienceType type;

    private LocalDate startDate;

    private LocalDate endDate;

    private boolean current;

    @Size(max = 1000, message = "description must be at most 1000 characters")
    private String description;

    /**
     * An end date is only rejected when the candidate says the role is over.
     *
     * <p>{@code current} with an end date is a contradiction — "I still work
     * there, but I stopped in March" — but current without one is the normal
     * case and must not be forced to invent a future date. Clearing the end
     * date on the server side would be silent editing of what the user sent,
     * so it is a validation error they can actually see and fix instead.</p>
     */
    @jakarta.validation.constraints.AssertTrue(
            message = "a current role must not have an endDate")
    public boolean isCurrentAndEndDateNotBothSet() {
        return !(current && endDate != null);
    }

    @jakarta.validation.constraints.AssertTrue(
            message = "endDate must not be earlier than startDate")
    public boolean isDateOrderConsistent() {
        if (startDate == null || endDate == null) {
            return true;
        }
        return !endDate.isBefore(startDate);
    }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getCompany() { return company; }
    public void setCompany(String company) { this.company = company; }
    public ExperienceType getType() { return type; }
    public void setType(ExperienceType type) { this.type = type; }
    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }
    public boolean isCurrent() { return current; }
    public void setCurrent(boolean current) { this.current = current; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
}
