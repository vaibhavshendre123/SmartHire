package com.example.smarthire.service;

import com.example.smarthire.dto.response.MatchResult;
import com.example.smarthire.dto.response.RecommendedJobResponse;
import com.example.smarthire.entity.CandidateProfile;
import com.example.smarthire.entity.Job;
import com.example.smarthire.enums.JobStatus;
import com.example.smarthire.exception.NotFoundException;
import com.example.smarthire.repository.ApplicationRepository;
import com.example.smarthire.repository.CandidateProfileRepository;
import com.example.smarthire.repository.JobRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Answers "why is this job recommended to me?".
 *
 * <p>Two operations, one dependency: {@link MatchingService} does the
 * arithmetic, this class owns the data it needs — which candidate profile,
 * which jobs, and which applications to exclude.</p>
 *
 * <h2>Bounded by design</h2>
 * <p>Recommendations score the {@value #RECOMMENDATION_POOL} most recent
 * published postings and return the top N. That is a deliberate first
 * version: scoring is a handful of string comparisons per job, so a pool of
 * that size is microseconds of CPU, while unbounded scoring or a background
 * recomputation pipeline would be complexity SmartHire does not need yet.
 * When the catalog outgrows the pool, the scoring stays and a precomputed
 * table slots in behind this class — no controller or DTO changes.</p>
 */
@Service
public class RecommendationService {

    /** Recent postings considered for a recommendation round. */
    static final int RECOMMENDATION_POOL = 200;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private CandidateProfileRepository candidateProfileRepository;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private MatchingService matchingService;

    @Autowired
    private JobService jobService;

    /**
     * Score one job for one candidate.
     *
     * <p>The job's visibility is enforced first, so a candidate cannot use
     * this endpoint to probe for draft postings.</p>
     */
    @Transactional(readOnly = true)
    public MatchResult matchForJob(String candidateEmail, Long jobId) {
        Job job = jobService.visibleJob(jobId);
        return matchingService.match(requireProfile(candidateEmail), job);
    }

    /**
     * The candidate's best-matching open jobs, strongest first, excluding
     * anything they have already applied to.
     */
    @Transactional(readOnly = true)
    public List<RecommendedJobResponse> recommendedFor(String candidateEmail, int limit) {
        CandidateProfile candidate = requireProfile(candidateEmail);
        Set<Long> applied = new LinkedHashSet<>(
                applicationRepository.findAppliedJobIdsByCandidateEmail(candidateEmail));

        Map<Long, Job> pool = jobRepository.findByStatus(
                        JobStatus.PUBLISHED,
                        PageRequest.of(0, RECOMMENDATION_POOL, Sort.by(Sort.Direction.DESC, "createdAt")))
                .getContent().stream()
                .filter(job -> !applied.contains(job.getId()))
                .collect(Collectors.toMap(Job::getId, job -> job, (first, second) -> first));

        return pool.values().stream()
                .map(job -> scored(job, matchingService.match(candidate, job)))
                .sorted(Comparator.comparingInt(RecommendedJobResponse::getMatchScore).reversed())
                .limit(Math.max(1, limit))
                .toList();
    }

    private RecommendedJobResponse scored(Job job, MatchResult match) {
        RecommendedJobResponse response = new RecommendedJobResponse();
        response.setMatchScore(match.getScore());
        response.setMatchedSkills(match.getMatchedSkills());
        response.setMissingSkills(match.getMissingSkills());
        response.setJob(jobService.toResponse(job));
        return response;
    }

    private CandidateProfile requireProfile(String email) {
        Optional<CandidateProfile> profile = candidateProfileRepository.findByUserEmail(email);
        return profile.orElseThrow(() -> new NotFoundException(
                "Create your candidate profile to get matched with jobs"));
    }
}
