package com.example.smarthire.service;

import com.example.smarthire.dto.response.ApplicationResponse;
import com.example.smarthire.entity.Application;
import com.example.smarthire.entity.CandidateProfile;
import com.example.smarthire.entity.Job;
import com.example.smarthire.enums.ApplicationStatus;
import com.example.smarthire.enums.JobStatus;
import com.example.smarthire.exception.ConflictException;
import com.example.smarthire.exception.NotFoundException;
import com.example.smarthire.repository.ApplicationRepository;
import com.example.smarthire.repository.CandidateProfileRepository;
import com.example.smarthire.repository.JobRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class ApplicationService {

    /** Ceiling for the unpaginated application lists. */
    private static final int MAX_LIST_SIZE = 500;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private CandidateProfileRepository candidateProfileRepository;

    /**
     * Records a candidate's application to a job.
     *
     * <p><b>Only PUBLISHED jobs can be applied to.</b> Previously any job id
     * worked, so a candidate could apply to a DRAFT (invisible in the public
     * list) or a CLOSED posting, and the application would be silently
     * accepted.</p>
     *
     * <p>A DRAFT reports <b>404</b> — telling the caller "that job exists but
     * is not open" would confirm an unpublished posting exists. A CLOSED job
     * reports <b>409</b>: it was public earlier, so acknowledging it is no
     * longer a leak, and the clearer message helps the candidate.</p>
     *
     * @throws NotFoundException when the job does not exist or is not published
     * @throws ConflictException when the job is closed, or the candidate has
     *                           already applied
     */
    @Transactional
    public ApplicationResponse applyApplication(Long jobId, String candidateEmail) {
        Job job = jobRepository.findById(jobId)
                .orElseThrow(() -> new NotFoundException("Job not found with id: " + jobId));

        if (job.getStatus() == JobStatus.DRAFT) {
            throw new NotFoundException("Job not found with id: " + jobId);
        }
        if (job.getStatus() != JobStatus.PUBLISHED) {
            throw new ConflictException("This job is no longer accepting applications");
        }

        CandidateProfile candidate = candidateProfileRepository.findByUserEmail(candidateEmail)
                .orElseThrow(() -> new NotFoundException("Candidate profile not found with email: " + candidateEmail));

        // Duplicate application is a state conflict, not a malformed request.
        if (applicationRepository.existsByJobIdAndCandidateId(jobId, candidate.getId())) {
            throw new ConflictException("You have already applied for this job");
        }

        Application application = new Application();
        application.setJob(job);
        application.setCandidate(candidate);
        application.setStatus(ApplicationStatus.APPLIED);
        application.setMatchScore(calculateMatchScore(candidate.getSkills(), job.getRequiredSkills()));
        application.setAppliedAt(LocalDateTime.now());

        return toResponse(applicationRepository.save(application));
    }

    /** The candidate's own applications, best match first, bounded. */
    @Transactional(readOnly = true)
    public List<ApplicationResponse> getMyApplications(String candidateEmail) {
        Pageable newestFirst = PageRequest.of(0, MAX_LIST_SIZE,
                Sort.by(Sort.Direction.DESC, "appliedAt"));
        return applicationRepository.findByCandidateUserEmail(candidateEmail, newestFirst).stream()
                .sorted(byMatchScore())
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    /**
     * Applicants for one job — recruiters only, reached through an ownership
     * check in the controller.
     */
    @Transactional(readOnly = true)
    public List<ApplicationResponse> getApplicationsForJob(Long jobId) {
        Pageable newestFirst = PageRequest.of(0, MAX_LIST_SIZE,
                Sort.by(Sort.Direction.DESC, "appliedAt"));
        return applicationRepository.findByJobId(jobId, newestFirst).stream()
                .sorted(byMatchScore())
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    /** Used by controllers for ownership checks before mutating an application. */
    @Transactional(readOnly = true)
    public Long findJobIdForApplication(Long applicationId) {
        return applicationRepository.findById(applicationId)
                .map(app -> app.getJob().getId())
                .orElseThrow(() -> new NotFoundException("Application not found with id: " + applicationId));
    }

    /**
     * Applies the status state machine and persists the result.
     *
     * @throws IllegalArgumentException when the move is not legal for the
     *                                  application's current status
     */
    @Transactional
    public ApplicationResponse updateApplicationStatus(Long id, ApplicationStatus status) {
        if (status == null) {
            throw new IllegalArgumentException("status is required");
        }
        Application application = applicationRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Application not found with id: " + id));

        ApplicationStatus current = application.getStatus();
        if (!current.canTransitionTo(status)) {
            throw new IllegalArgumentException(
                    "An application cannot move from " + current + " to " + status);
        }

        application.setStatus(status);
        return toResponse(applicationRepository.save(application));
    }

    /* ------------------------------------------------------------------ */
    /*  Mapping                                                            */
    /* ------------------------------------------------------------------ */

    private ApplicationResponse toResponse(Application app) {
        ApplicationResponse response = new ApplicationResponse();
        response.setId(app.getId());
        response.setJobId(app.getJob() != null ? app.getJob().getId() : null);
        response.setJobTitle(app.getJob().getTitle());
        response.setStatus(app.getStatus().name());
        response.setMatchScore(app.getMatchScore());
        response.setAppliedAt(app.getAppliedAt());
        return response;
    }

    /**
     * Best match first.
     *
     * <p>{@code Comparator.comparingInt(Application::getMatchScore)} unboxes
     * the score, so a single null value threw {@link NullPointerException} and
     * surfaced as a 500 for an otherwise valid request. Nulls sort last
     * instead of crashing.</p>
     */
    private Comparator<Application> byMatchScore() {
        return Comparator.comparing(
                Application::getMatchScore,
                Comparator.nullsLast(Comparator.<Integer>reverseOrder()));
    }

    private int calculateMatchScore(String candidateSkills, String jobSkills) {
        if (candidateSkills == null || candidateSkills.isBlank() || jobSkills == null || jobSkills.isBlank()) {
            return 0;
        }
        Set<String> candSet = Arrays.stream(candidateSkills.split(","))
                .map(String::trim).map(String::toLowerCase).collect(Collectors.toSet());
        Set<String> jobSet = Arrays.stream(jobSkills.split(","))
                .map(String::trim).map(String::toLowerCase).collect(Collectors.toSet());
        candSet.retainAll(jobSet);
        if (jobSet.isEmpty()) return 0;
        return (int) ((candSet.size() / (double) jobSet.size()) * 100);
    }
}
