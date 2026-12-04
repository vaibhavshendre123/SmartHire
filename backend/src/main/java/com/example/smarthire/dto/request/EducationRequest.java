package com.example.smarthire.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * One education entry, as submitted by the onboarding wizard.
 *
 * <p>Only degree and institution are required. Everything else is genuinely
 * forgettable — the year someone started, the exact grade — and a step that
 * refuses to advance over a missing grade field is a step the candidate
 * abandons. Missing values cost nothing: this data is not yet used by
 * matching, so an incomplete entry is still a useful entry.</p>
 */
public class EducationRequest {

    @NotBlank(message = "degree is required")
    @Size(max = 120, message = "degree must be at most 120 characters")
    private String degree;

    @NotBlank(message = "institution is required")
    @Size(max = 200, message = "institution must be at most 200 characters")
    private String institution;

    @Size(max = 160, message = "fieldOfStudy must be at most 160 characters")
    private String fieldOfStudy;

    @Min(value = 1900, message = "startYear must be 1900 or later")
    @Max(value = 2200, message = "startYear must be 2200 or earlier")
    private Integer startYear;

    @Min(value = 1900, message = "endYear must be 1900 or later")
    @Max(value = 2200, message = "endYear must be 2200 or earlier")
    private Integer endYear;

    @Size(max = 60, message = "grade must be at most 60 characters")
    private String grade;

    /**
     * Rejects an end year before the start year.
     *
     * <p>Bean validation rather than a database CHECK alone, so the caller
     * gets a message naming the field instead of a 500 from the constraint
     * violation handler. The CHECK in V6 stays as the backstop for any writer
     * that is not this DTO.</p>
     */
    @jakarta.validation.constraints.AssertTrue(
            message = "endYear must not be earlier than startYear")
    public boolean isYearOrderConsistent() {
        if (startYear == null || endYear == null) {
            return true;
        }
        return endYear >= startYear;
    }

    public String getDegree() { return degree; }
    public void setDegree(String degree) { this.degree = degree; }
    public String getInstitution() { return institution; }
    public void setInstitution(String institution) { this.institution = institution; }
    public String getFieldOfStudy() { return fieldOfStudy; }
    public void setFieldOfStudy(String fieldOfStudy) { this.fieldOfStudy = fieldOfStudy; }
    public Integer getStartYear() { return startYear; }
    public void setStartYear(Integer startYear) { this.startYear = startYear; }
    public Integer getEndYear() { return endYear; }
    public void setEndYear(Integer endYear) { this.endYear = endYear; }
    public String getGrade() { return grade; }
    public void setGrade(String grade) { this.grade = grade; }
}
