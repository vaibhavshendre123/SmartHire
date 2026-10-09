package com.example.smarthire.dto.response;

import java.util.List;
import java.util.Map;

/**
 * An explainable match between one candidate and one job.
 *
 * <p>The number alone is not the feature — {@code "92% because these skills
 * match, this experience fits, and these skills are missing"} is. Every
 * component is reported individually, and {@code null} means <i>not
 * evaluable</i> (one side did not supply the data) rather than "no match",
 * which is what lets the score renormalise over the components that actually
 * exist instead of punishing a candidate for an empty optional field.</p>
 *
 * <pre>
 * {
 *   "score": 92,
 *   "matchedSkills": ["Java", "Spring Boot"],
 *   "missingSkills": ["Kubernetes"],
 *   "skillsScore": 95,
 *   "experienceScore": 100,
 *   "locationScore": 100,
 *   "salaryScore": null,        // neither side supplied a range
 *   "workModeScore": 100,
 *   "experienceMatch": true,
 *   "locationMatch": true,
 *   "salaryMatch": null,
 *   "workModeMatch": true,
 *   "weights": { "skills": 56, "experience": 22, "location": 11, "workMode": 11 }
 * }
 * </pre>
 */
public class MatchResult {

    /** 0–100, weighted over the components that were evaluable. */
    private int score;

    private List<String> matchedSkills = List.of();
    private List<String> missingSkills = List.of();

    private Integer skillsScore;
    private Integer experienceScore;
    private Integer locationScore;
    private Integer salaryScore;
    private Integer workModeScore;

    private Boolean experienceMatch;
    private Boolean locationMatch;
    private Boolean salaryMatch;
    private Boolean workModeMatch;

    /** Component → share of the final score, in percent; sums to 100. */
    private Map<String, Integer> weights = Map.of();

    public int getScore() {
        return score;
    }

    public void setScore(int score) {
        this.score = score;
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

    public Integer getSkillsScore() {
        return skillsScore;
    }

    public void setSkillsScore(Integer skillsScore) {
        this.skillsScore = skillsScore;
    }

    public Integer getExperienceScore() {
        return experienceScore;
    }

    public void setExperienceScore(Integer experienceScore) {
        this.experienceScore = experienceScore;
    }

    public Integer getLocationScore() {
        return locationScore;
    }

    public void setLocationScore(Integer locationScore) {
        this.locationScore = locationScore;
    }

    public Integer getSalaryScore() {
        return salaryScore;
    }

    public void setSalaryScore(Integer salaryScore) {
        this.salaryScore = salaryScore;
    }

    public Integer getWorkModeScore() {
        return workModeScore;
    }

    public void setWorkModeScore(Integer workModeScore) {
        this.workModeScore = workModeScore;
    }

    public Boolean getExperienceMatch() {
        return experienceMatch;
    }

    public void setExperienceMatch(Boolean experienceMatch) {
        this.experienceMatch = experienceMatch;
    }

    public Boolean getLocationMatch() {
        return locationMatch;
    }

    public void setLocationMatch(Boolean locationMatch) {
        this.locationMatch = locationMatch;
    }

    public Boolean getSalaryMatch() {
        return salaryMatch;
    }

    public void setSalaryMatch(Boolean salaryMatch) {
        this.salaryMatch = salaryMatch;
    }

    public Boolean getWorkModeMatch() {
        return workModeMatch;
    }

    public void setWorkModeMatch(Boolean workModeMatch) {
        this.workModeMatch = workModeMatch;
    }

    public Map<String, Integer> getWeights() {
        return weights;
    }

    public void setWeights(Map<String, Integer> weights) {
        this.weights = weights;
    }
}
