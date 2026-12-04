package com.example.smarthire.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** The code a recruiter types back after the email arrives. */
public class VerifyCodeRequest {

    /** Six digits, enforced here so the error names the shape of the input. */
    @NotBlank(message = "code is required")
    @Pattern(regexp = "\\d{6}", message = "code must be the 6 digits from the email")
    private String code;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
}
