package com.example.smarthire.controller;

import com.example.smarthire.dto.request.JobQuery;
import com.example.smarthire.dto.request.JobRequest;
import com.example.smarthire.dto.response.JobResponse;
import com.example.smarthire.dto.response.MatchResult;
import com.example.smarthire.dto.response.RecommendedJobResponse;
import com.example.smarthire.entity.Job;
import com.example.smarthire.enums.JobSort;
import com.example.smarthire.enums.JobStatus;
import com.example.smarthire.exception.ForbiddenException;
import com.example.smarthire.exception.NotFoundException;
import com.example.smarthire.service.JobService;
import com.example.smarthire.service.ProfileService;
import com.example.smarthire.service.RecommendationService;
import com.example.smarthire.util.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/jobs")
public class JobController {

    /** Recommendation page size ceiling — a dashboard does not need 500 rows. */
    private static final int MAX_RECOMMENDED = 50;

    @Autowired
    private JobService jobService;

    @Autowired
    private ProfileService profileService;

    @Autowired
    private RecommendationService recommendationService;

    /* ------------------------------ Public reads --------------------------- */

    /**
     * Public listing. All filters are optional and applied by the database;
     * an empty query is the "newest published jobs" feed the SPA opens with.
     *
     * @param sort allow-listed ordering ({@code NEWEST|OLDEST|RELEVANT}) — an
     *             unknown value is a 400, never a field name reaching SQL
     */
    @GetMapping
    public ResponseEntity<Page<JobResponse>> getAllJobs(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String skill,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) Integer experience,
            @RequestParam(defaultValue = "NEWEST") JobSort sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        // Calls searchJobs directly rather than going through
        // JobService#getAllJobs: that method delegates internally, and an
        // internal call skips the Spring proxy — so the @Cacheable on
        // searchJobs would silently never run for the site's hottest route.
        return ResponseEntity.ok(jobService.searchJobs(
                new JobQuery(keyword, skill, location, experience, sort), safePage(page, size)));
    }

    /**
     * Filtered search — same engine as the listing above, exposed under the
     * path the frontend already calls. Kept as a distinct route so the
     * contract stays readable rather than because the logic differs.
     */
    @GetMapping("/search")
    public ResponseEntity<Page<JobResponse>> searchJobs(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String skill,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) Integer experience,
            @RequestParam(defaultValue = "NEWEST") JobSort sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(jobService.searchJobs(
                new JobQuery(keyword, skill, location, experience, sort), safePage(page, size)));
    }

    /**
     * Best-matching open jobs for the signed-in candidate, excluding postings
     * they have already applied to.
     *
     * <p>CANDIDATE only, and the profile must exist — this is personalised
     * data, so it can never fall through to the public GET rule.</p>
     */
    @GetMapping("/recommended")
    public ResponseEntity<List<RecommendedJobResponse>> recommendedJobs(
            @RequestParam(defaultValue = "10") int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), MAX_RECOMMENDED);
        return ResponseEntity.ok(recommendationService.recommendedFor(CurrentUser.email(), safeLimit));
    }

    /**
     * The match score for one job, with its explanation: matched and missing
     * skills plus per-component scores. Computed on demand from real data —
     * never a fabricated percentage.
     */
    @GetMapping("/{id}/match")
    public ResponseEntity<MatchResult> matchForJob(@PathVariable Long id) {
        // Visibility first: an unpublished posting must 404 here too.
        jobService.visibleJob(id);
        return ResponseEntity.ok(recommendationService.matchForJob(CurrentUser.email(), id));
    }

    @GetMapping("/{id}")
    public ResponseEntity<JobResponse> getJobById(@PathVariable Long id) {
        return ResponseEntity.ok(jobService.getJobById(id));
    }

    /* ---------------------------- Recruiter reads -------------------------- */

    /**
     * GET /jobs/recruiter/{recruiterId}
     *
     * <p>Role gating happens in {@code SecurityConfig} (single source of
     * truth); the check below is <i>data-level</i> — a recruiter may only list
     * their own postings, an admin may list any.</p>
     */
    @GetMapping("/recruiter/{recruiterId}")
    public ResponseEntity<List<JobResponse>> getJobsByRecruiter(@PathVariable Long recruiterId) {
        assertRecruiterAccess(recruiterId);
        return ResponseEntity.ok(jobService.getJobsByRecruiter(recruiterId));
    }

    /* ------------------------------- Writes -------------------------------- */

    /**
     * POST /api/v1/jobs
     *
     * <p>{@code recruiterId} is optional. When omitted, it is resolved from the
     * authenticated caller's company profile — so a recruiter can no longer
     * post jobs under somebody else's id.</p>
     */
    @PostMapping
    public ResponseEntity<JobResponse> createJob(
            @Valid @RequestBody JobRequest request,
            @RequestParam(required = false) Long recruiterId) {

        Long targetId = resolveRecruiterId(recruiterId);
        return ResponseEntity.ok(jobService.createJob(request, targetId));
    }

    /**
     * PATCH /api/v1/jobs/{id}/status?status=...
     *
     * <p>The transition itself is validated against the lifecycle in
     * {@link JobStatus} — a closed posting cannot be resurrected by a forged
     * request, and an illegal move is a 409 rather than a silent update.</p>
     */
    @PatchMapping("/{id}/status")
    public ResponseEntity<JobResponse> updateJobStatus(@PathVariable Long id,
                                                       @RequestParam JobStatus status) {
        Job job = jobService.findJob(id);
        jobService.assertJobOwnership(job, CurrentUser.email(), CurrentUser.hasAnyRole("ADMIN"));
        return ResponseEntity.ok(jobService.updateJobStatus(id, status));
    }

    /* ------------------------------ Helpers -------------------------------- */

    /** Uses the caller's own recruiter id unless an admin supplies one. */
    private Long resolveRecruiterId(Long requested) {
        if (CurrentUser.hasAnyRole("ADMIN")) {
            if (requested == null) {
                throw new NotFoundException("recruiterId is required when acting as ADMIN");
            }
            return requested;
        }

        Long ownId = profileService.findRecruiterProfileId(CurrentUser.email())
                .orElseThrow(() -> new NotFoundException(
                        "No company profile found for your account. Create one first."));

        if (requested != null && !requested.equals(ownId)) {
            throw new ForbiddenException("You may only post jobs under your own company profile");
        }
        return ownId;
    }

    private void assertRecruiterAccess(Long recruiterId) {
        if (CurrentUser.hasAnyRole("ADMIN")) {
            return;
        }
        Long ownId = profileService.findRecruiterProfileId(CurrentUser.email())
                .orElseThrow(() -> new NotFoundException(
                        "No company profile found for your account"));
        if (!ownId.equals(recruiterId)) {
            throw new ForbiddenException("You may only view your own jobs");
        }
    }

    /** Guards against absurd page sizes while keeping the parameter optional. */
    private Pageable safePage(int page, int size) {
        int safePageIndex = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        // Ordering is decided by JobService from the requested JobSort, so the
        // pageable deliberately carries none.
        return PageRequest.of(safePageIndex, safeSize);
    }
}
