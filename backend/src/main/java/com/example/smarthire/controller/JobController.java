package com.example.smarthire.controller;

import com.example.smarthire.dto.request.JobRequest;
import com.example.smarthire.dto.response.JobResponse;
import com.example.smarthire.entity.Job;
import com.example.smarthire.enums.JobStatus;
import com.example.smarthire.exception.ForbiddenException;
import com.example.smarthire.exception.NotFoundException;
import com.example.smarthire.service.JobService;
import com.example.smarthire.service.ProfileService;
import com.example.smarthire.util.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/jobs")
public class JobController {

    @Autowired
    private JobService jobService;

    @Autowired
    private ProfileService profileService;

    /* ------------------------------ Public reads --------------------------- */

    @GetMapping
    public ResponseEntity<Page<JobResponse>> getAllJobs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(jobService.getAllJobs(safePage(page, size)));
    }

    @GetMapping("/search")
    public ResponseEntity<Page<JobResponse>> searchJobs(
            @RequestParam(required = false) String skill,
            @RequestParam(required = false) String location,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(jobService.searchJobs(skill, location, safePage(page, size)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<JobResponse> getJobById(@PathVariable Long id) {
        return ResponseEntity.ok(jobService.getJobById(id));
    }

    /* ---------------------------- Recruiter reads -------------------------- */

    /**
     * GET /jobs/recruiter/{recruiterId}
     *
     * <p>A recruiter may only list their own postings; an admin may list any.
     * Previously any authenticated user could read another recruiter's jobs.</p>
     */
    @GetMapping("/recruiter/{recruiterId}")
    @PreAuthorize("hasAnyAuthority('RECRUITER','ADMIN')")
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
    @PreAuthorize("hasAnyAuthority('RECRUITER','ADMIN')")
    public ResponseEntity<JobResponse> createJob(
            @Valid @RequestBody JobRequest request,
            @RequestParam(required = false) Long recruiterId) {

        Long targetId = resolveRecruiterId(recruiterId);
        return ResponseEntity.ok(jobService.createJob(request, targetId));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyAuthority('RECRUITER','ADMIN')")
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
        return PageRequest.of(safePageIndex, safeSize);
    }
}
