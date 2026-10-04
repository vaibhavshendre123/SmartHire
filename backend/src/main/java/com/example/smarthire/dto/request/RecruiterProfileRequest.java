package com.example.smarthire.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class RecruiterProfileRequest {

    @NotBlank(message = "companyName is required")
    @Size(max = 150, message = "companyName must be at most 150 characters")
    private String companyName;

    @NotBlank(message = "designation is required")
    @Size(max = 120, message = "designation must be at most 120 characters")
    private String designation;

    public String getCompanyName() { return companyName; }
    public void setCompanyName(String companyName) { this.companyName = companyName; }
    public String getDesignation() { return designation; }
    public void setDesignation(String designation) { this.designation = designation; }
}
