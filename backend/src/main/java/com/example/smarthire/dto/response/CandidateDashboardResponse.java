package com.example.smarthire.dto.response;

import java.util.List;
import java.util.Map;

/**
 * Everything the candidate dashboard needs in one round trip.
 *
 * <p>The alternative — five parallel requests whose results the browser
 * stitches together — is slower on every reload and impossible to keep
 * consistent under load. The shape is deliberately narrow: counts and a
 * couple of short lists, never "all applications, all jobs".</p>
 */
public class CandidateDashboardResponse {

    private Map<String, Long> applicationsByStatus = Map.of();
    private long totalApplications;
    /** 0–100, computed server-side from the fields the profile actually has. */
    private int profileCompletion;
    private List<ApplicationResponse> recentApplications = List.of();
    private List<RecommendedJobResponse> recommendedJobs = List.of();

    public Map<String, Long> getApplicationsByStatus() {
        return applicationsByStatus;
    }

    public void setApplicationsByStatus(Map<String, Long> applicationsByStatus) {
        this.applicationsByStatus = applicationsByStatus;
    }

    public long getTotalApplications() {
        return totalApplications;
    }

    public void setTotalApplications(long totalApplications) {
        this.totalApplications = totalApplications;
    }

    public int getProfileCompletion() {
        return profileCompletion;
    }

    public void setProfileCompletion(int profileCompletion) {
        this.profileCompletion = profileCompletion;
    }

    public List<ApplicationResponse> getRecentApplications() {
        return recentApplications;
    }

    public void setRecentApplications(List<ApplicationResponse> recentApplications) {
        this.recentApplications = recentApplications;
    }

    public List<RecommendedJobResponse> getRecommendedJobs() {
        return recommendedJobs;
    }

    public void setRecommendedJobs(List<RecommendedJobResponse> recommendedJobs) {
        this.recommendedJobs = recommendedJobs;
    }
}
