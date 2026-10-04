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
import org.springframework.security.access.prepost.PreAuthorize;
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
     * Applications for a job — recruiter/admin only, and only for jobs the
     * caller owns. Previously any authenticated candidate could enumerate
     * every applicant for any job.
     */
    @GetMapping("/job/{jobId}")
    @PreAuthorize("hasAnyAuthority('RECRUITER','ADMIN')")
    public ResponseEntity<List<ApplicationResponse>> getApplicationsForJob(@PathVariable Long jobId) {
        assertOwnsJob(jobId);
        return ResponseEntity.ok(applicationService.getApplicationsForJob(jobId));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyAuthority('RECRUITER','ADMIN')")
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

    /** Ensures the job belongs to the calling recruiter (admins bypass). */
    private void assertOwnsJob(Long jobId) {
        if (CurrentUser.hasAnyRole("ADMIN")) {
            return;
        }
        Job job = jobService.findJob(jobId);
        if (job.getRecruiter() == null
                || job.getRecruiter().getUser() == null
                || !CurrentUser.email().equalsIgnoreCase(job.getRecruiter().getUser().getEmail())) {
            throw new ForbiddenException("This job does not belong to your account");
        }
    }

    /** Same ownership rule, reached via the application's job. */
    private void assertOwnsApplicationJob(Long applicationId) {
        if (CurrentUser.hasAnyRole("ADMIN")) {
            return;
        }
        Long jobId = applicationService.findJobIdForApplication(applicationId);
        assertOwnsJob(jobId);
    }
}
