package com.example.smarthire.dto.response;

import java.util.List;

/**
 * A job offered to a candidate together with the evidence for offering it.
 *
 * <p>Recommendations that arrive as an unexplained number get ignored; this
 * carries the score <i>and</i> the reason, so the UI can say "92% — matches
 * Java and Spring, missing Kubernetes".</p>
 */
public class RecommendedJobResponse {

    private int matchScore;
    private List<String> matchedSkills = List.of();
    private List<String> missingSkills = List.of();
    private JobResponse job;

    public int getMatchScore() {
        return matchScore;
    }

    public void setMatchScore(int matchScore) {
        this.matchScore = matchScore;
    }

    public List<String> getMatchedSkills() {
        return matchedSkills;
    }

    public void setMatchedSkills(List<String> matchedSkills) {
        this.matchedSkills = matchedSkills;
    }

    public List<String> getMissingSkills() {
        return missingSkills;
    }

    public void setMissingSkills(List<String> missingSkills) {
        this.missingSkills = missingSkills;
    }

    public JobResponse getJob() {
        return job;
    }

    public void setJob(JobResponse job) {
        this.job = job;
    }
}
