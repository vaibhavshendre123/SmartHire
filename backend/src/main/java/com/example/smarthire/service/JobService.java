package com.example.smarthire.service;

import com.example.smarthire.config.CacheConfig;
import com.example.smarthire.dto.request.JobQuery;
import com.example.smarthire.dto.request.JobRequest;
import com.example.smarthire.dto.response.JobResponse;
import com.example.smarthire.entity.Job;
import com.example.smarthire.entity.RecruiterProfile;
import com.example.smarthire.enums.CompanyVerificationStatus;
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
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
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

    @Autowired
    private JobCacheService jobCacheService;

    @Autowired
    private SkillService skillService;

    /* ------------------------------------------------------------------ */
    /*  Reads                                                              */
    /* ------------------------------------------------------------------ */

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
     *
     * <h2>Where caching stops</h2>
     *
     * <p>Only the PUBLISHED branch is cached, and that decision is made
     * <b>here, before</b> anything is put in the cache. The reason is that a
     * cache entry is shared across callers while visibility is not: put a
     * draft under id 7 and the next anonymous request for id 7 gets it. The
     * owner still reads their draft — it simply goes uncached, which costs a
     * query on a page only that recruiter visits.</p>
     */
    @Transactional(readOnly = true)
    public JobResponse getJobById(Long jobId) {
        Job job = visibleJob(jobId);
        if (job.getStatus() != JobStatus.PUBLISHED) {
            return toResponse(job);
        }
        return jobCacheService.publishedJob(job);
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
     * Filtered, sorted, paged search over <b>published</b> postings.
     *
     * <p>Every predicate is applied by the database (see
     * {@link JobSpecifications}) and only the requested page is materialised —
     * the previous implementation loaded rows and filtered them in Java, which
     * does not scale past a demo dataset. {@link JobSpecifications#from}
     * always adds {@code status = PUBLISHED}, which is also what makes it safe
     * to cache: the result can never depend on who asked.</p>
     *
     * <h2>Caching a page</h2>
     *
     * <p>The whole rendered page is cached under a key built from every
     * filter plus the page coordinates (see {@link
     * com.example.smarthire.util.CacheKeys#search}). Including the page
     * number is what makes this correct rather than clever: leave it out and
     * page 2 returns page 1's rows, which is the bug that makes paginated
     * caching a bad idea in most codebases. Keys are normalised so
     * {@code ?keyword=} and no keyword share an entry instead of duplicating
     * identical rows.</p>
     *
     * <p>The result is public, caller-independent data, so a shared entry
     * cannot leak anything — this would not be true of a personalised feed.</p>
     */
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheConfig.JOB_SEARCHES,
            key = "T(com.example.smarthire.util.CacheKeys).search(#query, #pageable)",
            unless = "#result == null")
    public Page<JobResponse> searchJobs(JobQuery query, Pageable pageable) {
        JobQuery safe = query == null ? JobQuery.empty() : query;
        return jobRepository.findAll(JobSpecifications.from(safe), orderingFor(safe, pageable))
                .map(JobService::toResponse);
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
                .map(JobService::toResponse)
                .collect(Collectors.toList());
    }

    /* ------------------------------------------------------------------ */
    /*  Writes                                                             */
    /* ------------------------------------------------------------------ */

    /**
     * Evicts on every job write.
     *
     * <p>{@code allEntries = true} rather than a per-id key: one mutation
     * changes a listing page ("newest published jobs"), a search result, a
     * recruiter's own list and the job's own detail — four caches' worth of
     * derived state whose keys cannot be enumerated, because the affected
     * keys are whatever queries happened to include this job. Clearing is
     * blunt, but bluntness here is correct and the TTL bounds the cost.</p>
     *
     * <p>Runs <b>after</b> the method succeeds (default {@code
     * beforeInvocation=false}), so a failed write does not throw away warm
     * entries that are still correct.</p>
     */
    @Transactional
    @Caching(evict = {
            @CacheEvict(cacheNames = CacheConfig.JOB_SEARCHES, allEntries = true),
            @CacheEvict(cacheNames = CacheConfig.PUBLISHED_JOBS, allEntries = true)
    })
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

        Job saved = jobRepository.save(job);
        // Normalise in the same transaction as the insert, so a posting never
        // exists with a skill string but no rows to match against.
        skillService.syncJobSkills(saved);
        return toResponse(saved);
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

    /** Same eviction rationale as {@link #createJob}. */
    @Transactional
    @Caching(evict = {
            @CacheEvict(cacheNames = CacheConfig.JOB_SEARCHES, allEntries = true),
            @CacheEvict(cacheNames = CacheConfig.PUBLISHED_JOBS, allEntries = true)
    })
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

        // The verification gate. Drafting is open to every recruiter — a
        // draft is private and costs nobody anything — but making a posting
        // public is the moment a fake company becomes somebody else's problem.
        //
        // Admins bypass it: they are the ones who review companies, and a
        // platform operation that cannot publish would have to verify itself
        // first, which is circular.
        if (status == JobStatus.PUBLISHED
                && !CurrentUser.hasAnyRole("ADMIN")
                && !canPublish(job.getRecruiter())) {
            throw new ForbiddenException(
                    "Verify your company before publishing jobs. "
                    + "Add your company details and confirm a company email address "
                    + "from the Company page — drafting stays available meanwhile.");
        }

        job.setStatus(status);
        return toResponse(jobRepository.save(job));
    }

    /**
     * Whether this recruiter's company may publish.
     *
     * <p>Fails closed in both directions: no company at all is a rejection,
     * and so is an unknown verification status. A company row that has never
     * been verified is exactly the case this gate exists to stop, so
     * "unknown means allowed" would make the whole check decorative.</p>
     */
    private boolean canPublish(RecruiterProfile recruiter) {
        if (recruiter == null || recruiter.getCompany() == null) {
            return false;
        }
        CompanyVerificationStatus status = recruiter.getCompany().getVerificationStatus();
        return status != null && status.canPublish();
    }

    /* ------------------------------------------------------------------ */
    /*  Mapping                                                            */
    /* ------------------------------------------------------------------ */

    /**
     * Single entity → DTO mapping used by every read/write path (previously
     * duplicated six times).
     *
     * <p><b>Static because the mapping is a pure function of the entity.</b>
     * That also makes it callable from {@link JobCacheService} without
     * injecting this bean, which is what keeps the two out of a circular
     * dependency: cache service needs the mapper, this service needs the
     * cache, and neither would be able to construct itself otherwise.</p>
     */
    static JobResponse toResponse(Job job) {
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
