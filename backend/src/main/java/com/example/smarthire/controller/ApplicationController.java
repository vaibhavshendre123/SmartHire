package com.example.smarthire.controller;

import com.example.smarthire.dto.response.ApplicationResponse;
import com.example.smarthire.enums.ApplicationStatus;
import com.example.smarthire.service.ApplicationService;
import com.example.smarthire.service.JobService;
import com.example.smarthire.entity.Job;
import com.example.smarthire.exception.ForbiddenException;
import com.example.smarthire.exception.NotFoundException;
import com.example.smarthire.util.CurrentUser;
import jakarta.validation.constraints.NotBlank;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Application endpoints.
 *
 * <p><b>Security model.</b> The caller's identity is always taken from the JWT
 * via {@link CurrentUser}. A legacy {@code candidateEmail} query parameter is
 * still accepted for backwards compatibility, but if present it must match the
 * authenticated caller — otherwise the request is rejected with 403. Previously
 * any authenticated user could act as anybody.</p>
 */
@RestController
@RequestMapping("/api/v1/applications")
public class ApplicationController {

    @Autowired
    private ApplicationService applicationService;

    @Autowired
    private JobService jobService;

    @PostMapping("/apply/{jobId}")
    public ResponseEntity<ApplicationResponse> apply(
            @PathVariable Long jobId,
            @RequestParam(required = false) String candidateEmail) {
        String email = CurrentUser.email();
        assertMatches(candidateEmail, email, "You may only apply with your own account");

        ApplicationResponse response = applicationService.applyApplication(jobId, email);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/my")
    public ResponseEntity<List<ApplicationResponse>> myApplications(
            @RequestParam(required = false) String candidateEmail) {
        String email = CurrentUser.email();
        assertMatches(candidateEmail, email, "You may only view your own applications");

        return ResponseEntity.ok(applicationService.getMyApplications(email));
    }

    /**
     * Applications for a job — role gate lives in {@code SecurityConfig};
     * the check here is data-level (only the owning recruiter's jobs).
     */
    @GetMapping("/job/{jobId}")
    public ResponseEntity<List<ApplicationResponse>> getApplicationsForJob(@PathVariable Long jobId) {
        assertOwnsJob(jobId);
        return ResponseEntity.ok(applicationService.getApplicationsForJob(jobId));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<ApplicationResponse> updateApplicationStatus(
            @PathVariable Long id,
            @RequestParam ApplicationStatus status) {
        assertOwnsApplicationJob(id);
        return ResponseEntity.ok(applicationService.updateApplicationStatus(id, status));
    }

    /* ------------------------------ Helpers -------------------------------- */

    /**
     * Rejects a supplied identity that does not match the authenticated caller.
     * A {@code null}/absent parameter is fine — the token decides.
     */
    private void assertMatches(String supplied, String actual, String message) {
        if (supplied != null && !supplied.isBlank() && !supplied.equalsIgnoreCase(actual)) {
            throw new ForbiddenException(message);
        }
    }

    /**
     * Ensures the job belongs to the calling recruiter.
     *
     * <p>Delegates to the single ownership rule in {@code JobService} so the
     * applications endpoints cannot drift from the jobs endpoints — this
     * helper used to be a second, slightly different copy of the same
     * check.</p>
     */
    private void assertOwnsJob(Long jobId) {
        Job job = jobService.findJob(jobId);
        jobService.assertJobOwnership(job, CurrentUser.emailOrNull(), CurrentUser.hasAnyRole("ADMIN"));
    }

    /** Same ownership rule, reached via the application's job. */
    private void assertOwnsApplicationJob(Long applicationId) {
        Long jobId = applicationService.findJobIdForApplication(applicationId);
        assertOwnsJob(jobId);
    }
}
