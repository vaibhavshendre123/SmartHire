package com.example.smarthire.service;

import com.example.smarthire.dto.response.CandidateDashboardResponse;
import com.example.smarthire.dto.response.JobResponse;
import com.example.smarthire.dto.response.RecommendedJobResponse;
import com.example.smarthire.dto.response.RecruiterDashboardResponse;
import com.example.smarthire.entity.CandidateProfile;
import com.example.smarthire.enums.JobStatus;
import com.example.smarthire.repository.ApplicationRepository;
import com.example.smarthire.repository.CandidateProfileRepository;
import com.example.smarthire.repository.JobRepository;
import com.example.smarthire.repository.RecruiterProfileRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Aggregated reads for the two dashboards.
 *
 * <p>Each method answers one screen with a handful of grouped queries. The
 * numbers come from the database, not from the client summing rows it happened
 * to receive, so two people looking at the same account always see the same
 * totals.</p>
 */
@Service
public class DashboardService {

    /** Recent rows a dashboard tile shows — not a data export. */
    private static final int RECENT = 5;

    /** Recommendation count embedded in the candidate dashboard. */
    private static final int RECOMMENDED = 4;

    /** The profile fields that count towards completion. Must stay in sync
     *  with what the profile form can actually ask for. */
    private static final int COMPLETION_STEPS = 7;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private CandidateProfileRepository candidateProfileRepository;

    @Autowired
    private RecruiterProfileRepository recruiterProfileRepository;

    @Autowired
    private ApplicationService applicationService;

    @Autowired
    private JobService jobService;

    @Autowired
    private RecommendationService recommendationService;

    @Transactional(readOnly = true)
    public CandidateDashboardResponse candidateDashboard(String email) {
        CandidateDashboardResponse dashboard = new CandidateDashboardResponse();

        Optional<CandidateProfile> profile = candidateProfileRepository.findByUserEmail(email);

        Map<String, Long> byStatus = group(applicationRepository.countByStatusForCandidate(email));
        dashboard.setApplicationsByStatus(byStatus);
        dashboard.setTotalApplications(sum(byStatus));
        dashboard.setProfileCompletion(profile.map(this::completion).orElse(0));

        if (profile.isPresent()) {
            dashboard.setRecentApplications(applicationService.recentForCandidate(email, RECENT));
            dashboard.setRecommendedJobs(recommendationService.recommendedFor(email, RECOMMENDED));
        }
        return dashboard;
    }

    @Transactional(readOnly = true)
    public RecruiterDashboardResponse recruiterDashboard(String email) {
        RecruiterDashboardResponse dashboard = new RecruiterDashboardResponse();

        Map<String, Long> jobs = group(jobRepository.countByStatusForRecruiter(email));
        Map<String, Long> applications = group(applicationRepository.countByStatusForRecruiter(email));

        dashboard.setJobsByStatus(jobs);
        dashboard.setTotalJobs(sum(jobs));
        dashboard.setActiveJobs(jobs.getOrDefault(JobStatus.PUBLISHED.name(), 0L));
        dashboard.setTotalApplications(sum(applications));
        dashboard.setShortlistedApplications(applications.getOrDefault("SHORTLISTED", 0L));
        dashboard.setNewApplications(applications.getOrDefault("APPLIED", 0L));

        dashboard.setRecentJobs(recruiterProfileRepository.findByUserEmail(email)
                .map(recruiter -> jobService.getJobsByRecruiter(recruiter.getId()))
                .orElse(List.<JobResponse>of())
                .stream()
                .limit(RECENT)
                .toList());
        dashboard.setRecentApplications(applicationService.recentForRecruiter(email, RECENT));

        return dashboard;
    }

    /**
     * Profile completion as a percentage of the fields the product asks for.
     *
     * <p>Computed here rather than in the browser: a client that hardcodes
     * the checklist drifts from the API the moment a field is added, and two
     * clients then disagree about whether a profile is ready.</p>
     */
    private int completion(CandidateProfile profile) {
        int filled = 0;
        filled += notBlank(profile.getFullName()) ? 1 : 0;
        filled += notBlank(profile.getSkills()) ? 1 : 0;
        filled += profile.getExperienceYears() != null ? 1 : 0;
        filled += notBlank(profile.getResumeLink()) ? 1 : 0;
        filled += notBlank(profile.getLocation()) ? 1 : 0;
        filled += profile.getPreferredWorkMode() != null ? 1 : 0;
        filled += profile.getExpectedSalaryMin() != null ? 1 : 0;
        return (int) Math.round((filled * 100.0) / COMPLETION_STEPS);
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    /** {@code [[STATUS, count], ...]} → {@code {STATUS: count}}. */
    private static Map<String, Long> group(List<Object[]> rows) {
        Map<String, Long> grouped = new LinkedHashMap<>();
        for (Object[] row : rows) {
            if (row == null || row.length < 2 || row[0] == null) {
                continue;
            }
            String key = row[0] instanceof Enum<?> value ? value.name() : String.valueOf(row[0]);
            grouped.put(key, row[1] instanceof Number number ? number.longValue() : 0L);
        }
        return grouped;
    }

    private static long sum(Map<String, Long> counts) {
        return counts.values().stream().mapToLong(Long::longValue).sum();
    }
}
