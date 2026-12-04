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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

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

    /**
     * The caller's own applications, paginated.
     *
     * <p>Previously this returned a flat list capped at 500 rows. That is
     * fine with ten records and becomes a memory and latency problem at five
     * hundred — and it forces the client to load everything before it can
     * show anything. Page size is clamped so a caller cannot ask for the
     * whole table in one request.</p>
     */
    @GetMapping("/my")
    public ResponseEntity<Page<ApplicationResponse>> myApplications(
            @RequestParam(required = false) String candidateEmail,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        String email = CurrentUser.email();
        assertMatches(candidateEmail, email, "You may only view your own applications");

        return ResponseEntity.ok(applicationService.getMyApplications(email, safePage(page, size)));
    }

    /**
     * Applications across every job the caller owns, in one paginated list.
     *
     * <p>This is the endpoint the recruiter pipeline screen uses. It is
     * preferred over the per-job route above because it can be paginated and
     * sorted as a single set — the per-job fan-out it replaces could only ever
     * produce "all of job 1, then all of job 2", which has no meaningful
     * page 2.</p>
     *
     * <p>The recruiter scope is the authenticated caller, never a parameter.</p>
     */
    @GetMapping("/recruiter")
    public ResponseEntity<Page<ApplicationResponse>> getMyRecruiterApplications(
            @RequestParam(required = false) Long jobId,
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(applicationService.getApplicationsForRecruiter(
                CurrentUser.email(), jobId, status, safePage(page, size)));
    }

    /**
     * Applications for a job — role gate lives in {@code SecurityConfig};
     * the check here is data-level (only the owning recruiter's jobs).
     *
     * @param status optional filter applied in the database, so a filtered
     *               view is paginated over the whole matching set rather than
     *               over one page of the unfiltered list
     */
    @GetMapping("/job/{jobId}")
    public ResponseEntity<Page<ApplicationResponse>> getApplicationsForJob(
            @PathVariable Long jobId,
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        assertOwnsJob(jobId);
        return ResponseEntity.ok(
                applicationService.getApplicationsForJob(jobId, status, safePage(page, size)));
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

    /**
     * "Have I already applied to this job?" — a single boolean, answered by
     * an indexed existence check.
     *
     * <p>The job-details page used to load a whole page of the candidate's
     * applications just to answer this, which is wasteful at ten rows and
     * <i>wrong</i> once a candidate has more applications than one page: the
     * Apply button would reappear for a job they had already applied to.
     * {@code existsByJobIdAndCandidateId} hits the {@code (job_id,
     * candidate_id)} unique index directly, so it stays correct at any size.</p>
     */
    @GetMapping("/my/check")
    public ResponseEntity<Map<String, Boolean>> hasApplied(@RequestParam Long jobId) {
        return ResponseEntity.ok(Map.of(
                "applied", applicationService.hasApplied(CurrentUser.email(), jobId)));
    }

    /**
     * Guards against absurd or negative page sizes while keeping the
     * parameters optional.
     *
     * <p>Clamping rather than rejecting: a UI that asks for page 999 of an
     * empty result set should get an empty page, not a 400 that a user cannot
     * act on. The ceiling of 100 matches the jobs endpoints, so no single
     * endpoint becomes the cheap way to pull an unbounded result set.</p>
     */
    private Pageable safePage(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
    }
}
