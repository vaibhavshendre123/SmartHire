package com.example.smarthire.service;

import com.example.smarthire.dto.request.JobQuery;
import com.example.smarthire.dto.request.JobRequest;
import com.example.smarthire.dto.response.JobResponse;
import com.example.smarthire.entity.Job;
import com.example.smarthire.entity.RecruiterProfile;
import com.example.smarthire.enums.JobSort;
import com.example.smarthire.enums.JobStatus;
import com.example.smarthire.exception.ApiErrorCode;
import com.example.smarthire.exception.ForbiddenException;
import com.example.smarthire.exception.InvalidTransitionException;
import com.example.smarthire.exception.NotFoundException;
import com.example.smarthire.repository.JobRepository;
import com.example.smarthire.repository.JobSpecifications;
import com.example.smarthire.repository.RecruiterProfileRepository;
import com.example.smarthire.util.CurrentUser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class JobService {

    /**
     * Hard ceiling on unpaginated list endpoints. A recruiter who posted
     * 50,000 roles must not be able to force the API to serialise all of them
     * with one request.
     */
    private static final int MAX_LIST_SIZE = 500;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private RecruiterProfileRepository recruiterProfileRepository;

    /* ------------------------------------------------------------------ */
    /*  Reads                                                              */
    /* ------------------------------------------------------------------ */

    /**
     * Public listing.
     *
     * <p>Only {@code PUBLISHED} jobs are returned — previously this called
     * {@code findAll}, which leaked unpublished DRAFT/CLOSED postings to
     * anonymous visitors. Recruiters still see their own drafts through
     * {@code /jobs/recruiter/{id}}.</p>
     *
     * <p>Runs through the same specification path as search, so both endpoints
     * filter, sort and page identically and neither can drift.</p>
     */
    @Transactional(readOnly = true)
    public Page<JobResponse> getAllJobs(String keyword, String skill, String location,
                                        Integer experience, JobSort sort, Pageable pageable) {
        return searchJobs(new JobQuery(keyword, skill, location, experience, sort), pageable);
    }

    /**
     * Public job lookup used by {@code GET /jobs/{id}}.
     *
     * <p>Visibility rule:</p>
     * <ul>
     *   <li>{@code PUBLISHED} — anyone, including anonymous visitors.</li>
     *   <li>anything else — the owning recruiter or an admin.</li>
     * </ul>
     *
     * <p>Previously every status was readable by id, so a candidate could
     * enumerate DRAFT and CLOSED postings straight after they were hidden
     * from the public list. Everyone else gets a <b>404</b> rather than a 403,
     * because a 403 would confirm the posting exists.</p>
     */
    @Transactional(readOnly = true)
    public JobResponse getJobById(Long jobId) {
        return toResponse(visibleJob(jobId));
    }

    /**
     * The entity behind {@link #getJobById}, for callers that need to score or
     * mutate it. Same visibility rule, one place.
     *
     * @throws NotFoundException when the job does not exist or the caller may
     *                           not see it
     */
    @Transactional(readOnly = true)
    public Job visibleJob(Long jobId) {
        Job job = findJob(jobId);
        if (canViewUnpublished(job)) {
            return job;
        }
        throw new NotFoundException(
                "Job not found with id: " + jobId, ApiErrorCode.JOB_NOT_FOUND);
    }

    /** True when the caller may see a non-PUBLISHED posting (owner or admin). */
    private boolean canViewUnpublished(Job job) {
        if (job.getStatus() == JobStatus.PUBLISHED) {
            return true;
        }
        if (CurrentUser.isAnonymous()) {
            return false;
        }
        if (CurrentUser.hasAnyRole("ADMIN")) {
            return true;
        }
        return isOwnedBy(job, CurrentUser.emailOrNull());
    }

    /** Case-insensitive ownership test. Fail-closed on a missing relationship. */
    private boolean isOwnedBy(Job job, String email) {
        if (email == null || job == null
                || job.getRecruiter() == null
                || job.getRecruiter().getUser() == null
                || job.getRecruiter().getUser().getEmail() == null) {
            return false;
        }
        return email.equalsIgnoreCase(job.getRecruiter().getUser().getEmail());
    }

    /** Entity lookup used by controllers for ownership checks. */
    @Transactional(readOnly = true)
    public Job findJob(Long jobId) {
        return jobRepository.findById(jobId)
                .orElseThrow(() -> new NotFoundException("Job not found with id: " + jobId));
    }

    /**
     * Filtered, sorted, paged search over published postings.
     *
     * <p>Every predicate is applied by the database (see
     * {@link JobSpecifications}) and only the requested page is materialised —
     * the previous implementation loaded rows and filtered them in Java, which
     * does not scale past a demo dataset.</p>
     */
    @Transactional(readOnly = true)
    public Page<JobResponse> searchJobs(JobQuery query, Pageable pageable) {
        JobQuery safe = query == null ? JobQuery.empty() : query;
        return jobRepository.findAll(JobSpecifications.from(safe), orderingFor(safe, pageable))
                .map(this::toResponse);
    }

    /**
     * The requested {@link JobSort} as a {@link Pageable} sort.
     *
     * <p>Spring Data applies the pageable's sort <i>after</i> the
     * specification, so it must be empty when the specification itself
     * ordered by relevance — otherwise the criteria ordering would be
     * replaced and "relevance" would silently mean "newest".</p>
     */
    private Pageable orderingFor(JobQuery query, Pageable pageable) {
        Sort sort = switch (query.sort()) {
            case OLDEST -> Sort.by(Sort.Direction.ASC, "createdAt");
            case RELEVANT -> query.hasNoKeyword()
                    ? Sort.by(Sort.Direction.DESC, "createdAt")
                    : Sort.unsorted();
            case NEWEST -> Sort.by(Sort.Direction.DESC, "createdAt");
        };
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort);
    }

    /**
     * A recruiter's own postings — capped and deterministically ordered so a
     * large account cannot force an unbounded response and so paging through
     * repeated calls does not reshuffle rows.
     */
    @Transactional(readOnly = true)
    public List<JobResponse> getJobsByRecruiter(Long recruiterId) {
        Pageable newestFirst = PageRequest.of(0, MAX_LIST_SIZE,
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return jobRepository.findByRecruiterId(recruiterId, newestFirst).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    /* ------------------------------------------------------------------ */
    /*  Writes                                                             */
    /* ------------------------------------------------------------------ */

    @Transactional
    public JobResponse createJob(JobRequest request, Long recruiterId) {
        RecruiterProfile recruiter = recruiterProfileRepository.findById(recruiterId)
                .orElseThrow(() -> new NotFoundException("Recruiter not found with id: " + recruiterId));

        Job job = new Job();
        job.setRecruiter(recruiter);
        job.setTitle(request.getTitle().trim());
        job.setDescription(request.getDescription().trim());
        job.setRequiredSkills(request.getRequiredSkills().trim());
        job.setExperienceRequired(request.getExperienceRequired());
        job.setLocation(request.getLocation().trim());
        job.setSalaryRange(trimToNull(request.getSalaryRange()));
        job.setWorkMode(request.getWorkMode());
        job.setStatus(JobStatus.DRAFT);

        return toResponse(jobRepository.save(job));
    }

    /**
     * Guards a job mutation: the caller must be the owning recruiter (admins
     * bypass).
     *
     * <p><b>Fails closed.</b> Previously a job whose {@code recruiter} or
     * {@code recruiter.user} relationship was missing returned early
     * <i>without</i> checking anything — a null owner granted access to
     * everyone. Now a broken relationship denies the mutation, because no
     * legitimate owner can be identified.</p>
     *
     * @throws ForbiddenException when the caller is not the owner, or when
     *                            ownership cannot be established at all
     */
    @Transactional(readOnly = true)
    public void assertJobOwnership(Job job, String callerEmail, boolean isAdmin) {
        if (isAdmin) {
            return;
        }
        if (!isOwnedBy(job, callerEmail)) {
            throw new ForbiddenException("This job does not belong to your account");
        }
    }

    @Transactional
    public JobResponse updateJobStatus(Long jobId, JobStatus status) {
        if (status == null) {
            throw new IllegalArgumentException("status is required");
        }
        Job job = findJob(jobId);
        JobStatus current = job.getStatus();
        if (!current.canTransitionTo(status)) {
            throw new InvalidTransitionException(
                    "A job cannot move from " + current + " to " + status);
        }
        job.setStatus(status);
        return toResponse(jobRepository.save(job));
    }

    /* ------------------------------------------------------------------ */
    /*  Mapping                                                            */
    /* ------------------------------------------------------------------ */

    /**
     * Single entity → DTO mapping used by every read/write path (previously
     * duplicated six times). Package-private so the recommendation service
     * can reuse it rather than growing a second, drifting copy.
     */
    JobResponse toResponse(Job job) {
        JobResponse response = new JobResponse();
        response.setId(job.getId());
        response.setTitle(job.getTitle());
        response.setDescription(job.getDescription());
        response.setRequiredSkills(job.getRequiredSkills());
        response.setExperienceRequired(job.getExperienceRequired());
        response.setLocation(job.getLocation());
        response.setSalaryRange(job.getSalaryRange());
        response.setWorkMode(job.getWorkMode());
        response.setStatus(job.getStatus());
        response.setCreatedAt(job.getCreatedAt());

        // Company name — recruiters and their company are the "employer" shown
        // to candidates. Null-safe because the relationship is optional.
        if (job.getRecruiter() != null) {
            response.setCompanyName(job.getRecruiter().getCompanyName());
        }
        return response;
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
