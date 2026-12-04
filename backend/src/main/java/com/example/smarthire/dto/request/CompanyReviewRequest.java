package com.example.smarthire.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * A reviewer's refusal, and why.
 *
 * <p>The reason is required and is shown to the company. Requiring it is a
 * product decision as much as a validation rule: "declined" without a reason
 * sends the applicant back to guess, and guessing wrong is how a queue fills
 * with resubmissions that will be refused the same way.</p>
 */
public class CompanyReviewRequest {

    @NotBlank(message = "reason is required")
    @Size(max = 500, message = "reason must be at most 500 characters")
    private String reason;

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
