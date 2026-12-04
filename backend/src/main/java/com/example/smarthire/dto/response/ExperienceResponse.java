package com.example.smarthire.dto.response;

import com.example.smarthire.enums.ExperienceType;

import java.time.LocalDate;

/** A work-history entry, as returned to its owner. */
public class ExperienceResponse {
    private Long id;
    private String title;
    private String company;
    private ExperienceType type;
    private LocalDate startDate;
    private LocalDate endDate;
    private boolean current;
    private String description;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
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
