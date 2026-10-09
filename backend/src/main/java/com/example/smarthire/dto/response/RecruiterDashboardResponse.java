package com.example.smarthire.dto.response;

import java.util.List;
import java.util.Map;

/**
 * Everything the recruiter dashboard needs in one round trip.
 *
 * <p>The browser used to render this page with one request for the job list
 * plus one request <i>per job</i> for its applications — a recruiter with 40
 * postings fired 41 requests to draw one screen. These aggregates are a
 * single query-backed call instead, and return only the recent rows the page
 * actually shows.</p>
 */
public class RecruiterDashboardResponse {

    private Map<String, Long> jobsByStatus = Map.of();
    private long totalJobs;
    private long activeJobs;
    private long totalApplications;
    private long shortlistedApplications;
    private long newApplications;
    private List<JobResponse> recentJobs = List.of();
    private List<ApplicationResponse> recentApplications = List.of();

    public Map<String, Long> getJobsByStatus() {
        return jobsByStatus;
    }

    public void setJobsByStatus(Map<String, Long> jobsByStatus) {
        this.jobsByStatus = jobsByStatus;
    }

    public long getTotalJobs() {
        return totalJobs;
    }

    public void setTotalJobs(long totalJobs) {
        this.totalJobs = totalJobs;
    }

    public long getActiveJobs() {
        return activeJobs;
    }

    public void setActiveJobs(long activeJobs) {
        this.activeJobs = activeJobs;
    }

    public long getTotalApplications() {
        return totalApplications;
    }

    public void setTotalApplications(long totalApplications) {
        this.totalApplications = totalApplications;
    }

    public long getShortlistedApplications() {
        return shortlistedApplications;
    }

    public void setShortlistedApplications(long shortlistedApplications) {
        this.shortlistedApplications = shortlistedApplications;
    }

    public long getNewApplications() {
        return newApplications;
    }

    public void setNewApplications(long newApplications) {
        this.newApplications = newApplications;
    }

    public List<JobResponse> getRecentJobs() {
        return recentJobs;
    }

    public void setRecentJobs(List<JobResponse> recentJobs) {
        this.recentJobs = recentJobs;
    }

    public List<ApplicationResponse> getRecentApplications() {
        return recentApplications;
    }

    public void setRecentApplications(List<ApplicationResponse> recentApplications) {
        this.recentApplications = recentApplications;
    }
}
