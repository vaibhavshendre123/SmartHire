package com.example.smarthire.service;

import com.example.smarthire.dto.response.ApplicationResponse;
import com.example.smarthire.entity.Application;
import com.example.smarthire.entity.CandidateProfile;
import com.example.smarthire.entity.Job;
import com.example.smarthire.enums.ApplicationStatus;
import com.example.smarthire.enums.JobStatus;
import com.example.smarthire.exception.ApiErrorCode;
import com.example.smarthire.exception.ConflictException;
import com.example.smarthire.exception.InvalidTransitionException;
import com.example.smarthire.exception.NotFoundException;
import com.example.smarthire.repository.ApplicationRepository;
import com.example.smarthire.repository.CandidateProfileRepository;
import com.example.smarthire.repository.JobRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class ApplicationService {

    private static final Logger log = LoggerFactory.getLogger(ApplicationService.class);

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private CandidateProfileRepository candidateProfileRepository;

    @Autowired
    private MatchingService matchingService;

    @Autowired
    private EmailNotificationService emailNotificationService;

    /**
     * Records a candidate's application to a job.
     *
     * <p><b>Only PUBLISHED jobs can be applied to.</b> Previously any job id
     * worked, so a candidate could apply to a DRAFT (invisible in the public
     * list) or a CLOSED posting, and the application would be silently
     * accepted.</p>
     *
     * <p>A DRAFT or PAUSED posting reports <b>404</b> — telling the caller
     * "that job exists but is not open" would confirm an unlisted posting
     * exists. A CLOSED job reports <b>409</b>: it was public earlier, so
     * acknowledging it is no longer a leak, and the clearer message helps the
     * candidate.</p>
     *
     * <p><b>Duplicate protection is two-layered.</b> The existence check below
     * produces the friendly 409 in the normal case; two requests racing past
     * it both attempt the insert and the {@code (job_id, candidate_id)}
     * unique constraint stops the second — which is caught here so the
     * constraint error never reaches the client as a generic "record already
     * exists".</p>
     *
     * @throws NotFoundException when the job does not exist or is not published
     * @throws ConflictException when the job is closed, or the candidate has
     *                           already applied
     */
    @Transactional
    public ApplicationResponse applyApplication(Long jobId, String candidateEmail) {
        Job job = jobRepository.findById(jobId)
                .orElseThrow(() -> new NotFoundException(
                        "Job not found with id: " + jobId, ApiErrorCode.JOB_NOT_FOUND));

        if (job.getStatus() == JobStatus.DRAFT || job.getStatus() == JobStatus.PAUSED) {
            // Not open to the public: a 403/409 would confirm it exists.
            throw new NotFoundException(
                    "Job not found with id: " + jobId, ApiErrorCode.JOB_NOT_FOUND);
        }
        if (!job.getStatus().acceptsApplications()) {
            throw new ConflictException(
                    "This job is no longer accepting applications", ApiErrorCode.JOB_CLOSED);
        }

        CandidateProfile candidate = candidateProfileRepository.findByUserEmail(candidateEmail)
                .orElseThrow(() -> new NotFoundException(
                        "Candidate profile not found with email: " + candidateEmail,
                        ApiErrorCode.PROFILE_NOT_FOUND));

        // Duplicate application is a state conflict, not a malformed request.
        if (applicationRepository.existsByJobIdAndCandidateId(jobId, candidate.getId())) {
            throw new ConflictException(
                    "You have already applied for this job", ApiErrorCode.ALREADY_APPLIED);
        }

        Application application = new Application();
        application.setJob(job);
        application.setCandidate(candidate);
        application.setStatus(ApplicationStatus.APPLIED);
        application.setMatchScore(matchingService.match(candidate, job).getScore());
        application.setAppliedAt(LocalDateTime.now());

        try {
            Application saved = applicationRepository.save(application);
            // Queued in the SAME transaction as the insert (see
            // EmailNotificationService), so a committed application always
            // has its notification and a rolled-back one never does.
            emailNotificationService.onApplicationReceived(saved);
            return toResponse(saved);
        } catch (DataIntegrityViolationException raceLost) {
            // Somebody inserted the same pair between the check and the insert.
            log.info("Lost duplicate-application race for job {} and candidate {}",
                    jobId, candidate.getId());
            throw new ConflictException(
                    "You have already applied for this job", ApiErrorCode.ALREADY_APPLIED);
        }
    }

    /**
     * The candidate's own applications, best match first.
     *
     * <p><b>Ordering is the database's job, not the application's.</b> This
     * used to fetch a bounded page and then re-sort it in memory with
     * {@link #byMatchScore()} — which is fine while every row fits in one
     * response, and wrong the moment the list is paginated: sorting page 0
     * tells you nothing about which rows belong on page 1, so paging would
     * silently duplicate and skip rows. The sort now travels in the
     * {@link Pageable} and is applied by MySQL across the whole result set.</p>
     *
     * <p>MySQL sorts NULL {@code match_score} last under {@code DESC}, which
     * is the same "nulls last" policy the in-memory comparator had, so
     * applications written before scoring existed still land at the bottom
     * rather than crashing the sort.</p>
     */
    @Transactional(readOnly = true)
    public Page<ApplicationResponse> getMyApplications(String candidateEmail, Pageable pageable) {
        return applicationRepository
                .findPageByCandidateUserEmail(candidateEmail, bestMatchFirst(pageable))
                .map(this::toResponse);
    }

    /**
     * Applicants for one job — recruiters only, reached through an ownership
     * check in the controller.
     *
     * @param status optional status filter, applied in the database so that a
     *               filtered view is still paginated correctly. A recruiter
     *               with 500 applicants does not have "12 shortlisted" spread
     *               across client-side filtered pages.
     */
    @Transactional(readOnly = true)
    public Page<ApplicationResponse> getApplicationsForJob(Long jobId, ApplicationStatus status,
                                                           Pageable pageable) {
        return applicationRepository
                .findPageByJobId(jobId, status, bestMatchFirst(pageable))
                .map(this::toResponse);
    }

    /**
     * Applications across all of the recruiter's jobs, in one paginated list.
     *
     * <p>Replaces the client-side fan-out described on the repository method.
     * The recruiter identity is the authenticated caller's own email — it is
     * never taken from the request — so this cannot be used to read another
     * recruiter's pipeline.</p>
     */
    @Transactional(readOnly = true)
    public Page<ApplicationResponse> getApplicationsForRecruiter(String recruiterEmail,
                                                                 Long jobId,
                                                                 ApplicationStatus status,
                                                                 Pageable pageable) {
        return applicationRepository
                .findPageForRecruiter(recruiterEmail, jobId, status, bestMatchFirst(pageable))
                .map(this::toResponse);
    }

    /**
     * Whether the candidate has already applied to the given job.
     *
     * <p>Backed by the {@code (job_id, candidate_id)} unique index, so this is
     * an index seek rather than a scan, and unlike "load a page and look" it
     * cannot give the wrong answer for a candidate with many applications.</p>
     *
     * <p>Returns {@code false} for a caller with no candidate profile: they
     * cannot have applied, and treating a missing profile as "not applied" is
     * both correct and fail-safe, since applying will fail on the profile
     * lookup anyway.</p>
     */
    @Transactional(readOnly = true)
    public boolean hasApplied(String candidateEmail, Long jobId) {
        return candidateProfileRepository.findByUserEmail(candidateEmail)
                .map(candidate -> applicationRepository.existsByJobIdAndCandidateId(
                        jobId, candidate.getId()))
                .orElse(false);
    }

    /** Used by controllers for ownership checks before mutating an application. */
    @Transactional(readOnly = true)
    public Long findJobIdForApplication(Long applicationId) {        return applicationRepository.findById(applicationId)
                .map(app -> app.getJob().getId())
                .orElseThrow(() -> new NotFoundException("Application not found with id: " + applicationId));
    }

    /**
     * A short, newest-first slice for dashboards — deliberately separate from
     * {@link #getMyApplications}, which is the full (bounded, best-match)
     * history used by the applications page.
     */
    @Transactional(readOnly = true)
    public List<ApplicationResponse> recentForCandidate(String email, int limit) {
        return applicationRepository.findByCandidateUserEmail(email,
                        PageRequest.of(0, limit, Sort.by(Sort.Direction.DESC, "appliedAt")))
                .stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Applies the "best match first" ordering to a caller-supplied pageable.
     *
     * <p>Kept in one place so every application list sorts identically: match
     * score descending, then newest first as the tie-break. Ordering the
     * secondary column matters — without it, rows sharing the same score (very
     * common: unscored legacy rows are all null) would come back in whatever
     * order the storage engine felt like, and paging through them would
     * reshuffle on every request.</p>
     */
    private Pageable bestMatchFirst(Pageable pageable) {
        Sort order = Sort.by(Sort.Direction.DESC, "matchScore")
                .and(Sort.by(Sort.Direction.DESC, "appliedAt"));
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), order);
    }

    /** Newest applications across the recruiter's own jobs. */
    @Transactional(readOnly = true)
    public List<ApplicationResponse> recentForRecruiter(String email, int limit) {
        return applicationRepository.findRecentForRecruiter(email, PageRequest.of(0, limit))
                .stream()
                .map(this::toResponse)
                .toList();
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
            // A legal request about a record in the wrong state — 409, not 400.
            throw new InvalidTransitionException(
                    "An application cannot move from " + current + " to " + status);
        }

        application.setStatus(status);
        Application saved = applicationRepository.save(application);
        // Same transaction as the status write, so the email and the change
        // commit together — the whole reason this is an outbox and not a
        // send-then-continue.
        emailNotificationService.onApplicationStatusChanged(saved, current);
        return toResponse(saved);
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

        // Applicant summary — batch-fetched (see @BatchSize on Application),
        // so a list of 50 rows costs one extra query, not 50.
        CandidateProfile candidate = app.getCandidate();
        if (candidate != null) {
            response.setCandidateName(candidate.getFullName());
            response.setCandidateSkills(candidate.getSkills());
            response.setCandidateExperienceYears(candidate.getExperienceYears());
            response.setCandidateLocation(candidate.getLocation());
            response.setResumeLink(candidate.getResumeLink());
        }
        return response;
    }
}
