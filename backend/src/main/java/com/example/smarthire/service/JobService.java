package com.example.smarthire.service;

import com.example.smarthire.dto.request.JobRequest;
import com.example.smarthire.dto.response.JobResponse;
import com.example.smarthire.entity.Job;
import com.example.smarthire.entity.RecruiterProfile;
import com.example.smarthire.enums.JobStatus;
import com.example.smarthire.exception.ForbiddenException;
import com.example.smarthire.exception.NotFoundException;
import com.example.smarthire.repository.JobRepository;
import com.example.smarthire.repository.RecruiterProfileRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
public class JobService {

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
     * <p>Only {@code PUBLISHED} jobs are returned. Previously this called
     * {@code findAll}, which leaked unpublished DRAFT/CLOSED postings to
     * anonymous visitors. Recruiters still see their own drafts through
     * {@code /jobs/recruiter/{id}}.</p>
     */
    @Transactional(readOnly = true)
    public Page<JobResponse> getAllJobs(Pageable pageable) {
        return jobRepository.findByStatus(JobStatus.PUBLISHED, pageable).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public JobResponse getJobById(Long jobId) {
        return toResponse(findJob(jobId));
    }

    /** Entity lookup used by controllers for ownership checks. */
    @Transactional(readOnly = true)
    public Job findJob(Long jobId) {
        return jobRepository.findById(jobId)
                .orElseThrow(() -> new NotFoundException("Job not found with id: " + jobId));
    }

    @Transactional(readOnly = true)
    public Page<JobResponse> searchJobs(String skill, String location, Pageable pageable) {
        return jobRepository.search(JobStatus.PUBLISHED, toLikePattern(skill), toLikePattern(location), pageable)
                .map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public List<JobResponse> getJobsByRecruiter(Long recruiterId) {
        return jobRepository.findByRecruiterId(recruiterId).stream()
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
        job.setStatus(JobStatus.DRAFT);

        return toResponse(jobRepository.save(job));
    }

    /**
     * Guards a job mutation: the caller must be the owning recruiter (admins
     * bypass).
     *
     * @throws ForbiddenException when another recruiter's job is targeted
     */
    @Transactional(readOnly = true)
    public void assertJobOwnership(Job job, String callerEmail, boolean isAdmin) {
        if (isAdmin || job.getRecruiter() == null || job.getRecruiter().getUser() == null) {
            return;
        }
        if (!callerEmail.equalsIgnoreCase(job.getRecruiter().getUser().getEmail())) {
            throw new ForbiddenException("This job does not belong to your account");
        }
    }

    @Transactional
    public JobResponse updateJobStatus(Long jobId, JobStatus status) {
        if (status == null) {
            throw new IllegalArgumentException("status is required");
        }
        Job job = findJob(jobId);
        job.setStatus(status);
        return toResponse(jobRepository.save(job));
    }

    /* ------------------------------------------------------------------ */
    /*  Mapping                                                            */
    /* ------------------------------------------------------------------ */

    /**
     * Single entity → DTO mapping used by every read/write path (previously
     * duplicated six times).
     */
    private JobResponse toResponse(Job job) {
        JobResponse response = new JobResponse();
        response.setId(job.getId());
        response.setTitle(job.getTitle());
        response.setDescription(job.getDescription());
        response.setRequiredSkills(job.getRequiredSkills());
        response.setExperienceRequired(job.getExperienceRequired());
        response.setLocation(job.getLocation());
        response.setSalaryRange(job.getSalaryRange());
        response.setStatus(job.getStatus());
        response.setCreatedAt(job.getCreatedAt());

        // Company name — recruiters and their company are the "employer" shown
        // to candidates. Null-safe because the relationship is optional.
        if (job.getRecruiter() != null) {
            response.setCompanyName(job.getRecruiter().getCompanyName());
        }
        return response;
    }

    private String toLikePattern(String value) {
        if (value == null || value.isBlank()) {
            return "%";
        }
        return "%" + value.trim().toLowerCase(Locale.ROOT) + "%";
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
