package com.example.smarthire.service;

import com.example.smarthire.dto.response.MatchResult;
import com.example.smarthire.entity.CandidateProfile;
import com.example.smarthire.entity.Job;
import com.example.smarthire.entity.Skill;
import com.example.smarthire.enums.WorkMode;
import com.example.smarthire.util.SalaryRange;
import com.example.smarthire.util.SkillNormalizer;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Scores how well a candidate fits a job — the engine behind SmartHire's
 * "why is this recommended to me" answer.
 *
 * <h2>Design rules</h2>
 * <ul>
 *   <li><b>Pure.</b> No repository, no HTTP, no clock: one method that takes
 *       two entities and returns a number with its working shown. That makes
 *       it trivially testable and cheap to call from apply-time, detail-page
 *       and recommendation paths alike.</li>
 *   <li><b>Transparent.</b> Every component reports its own score, and the
 *       {@code weights} map shows exactly how much each contributed.</li>
 *   <li><b>Honest about missing data.</b> A component the product cannot
 *       evaluate (candidate never said where they live, job never named a
 *       work mode) returns {@code null} and is excluded — its weight is
 *       re-normalised across the components that exist. An empty optional
 *       field must not silently drag the score down, and a component must
 *       never be invented.</li>
 * </ul>
 *
 * <h2>Weights</h2>
 * <pre>
 *   skills 50% · experience 20% · location 10% · salary 10% · work mode 10%
 * </pre>
 *
 * <p>Changing a weight is a one-line change here and nowhere else.</p>
 */
@Service
public class MatchingService {

    public static final double WEIGHT_SKILLS = 0.50;
    public static final double WEIGHT_EXPERIENCE = 0.20;
    public static final double WEIGHT_LOCATION = 0.10;
    public static final double WEIGHT_SALARY = 0.10;
    public static final double WEIGHT_WORK_MODE = 0.10;

    /**
     * @param candidate the signed-in candidate's profile (never {@code null})
     * @param job       the posting to score against (never {@code null})
     * @return a populated {@link MatchResult}; {@code score} is 0–100
     */
    public MatchResult match(CandidateProfile candidate, Job job) {
        MatchResult result = new MatchResult();

        scoreSkills(candidate, job, result);
        scoreExperience(candidate, job, result);
        scoreLocation(candidate, job, result);
        scoreSalary(candidate, job, result);
        scoreWorkMode(candidate, job, result);

        result.setScore(weightedAverage(result));
        result.setWeights(shareOfTotal(result));
        return result;
    }

    /* ------------------------------ components ---------------------------- */

    /**
     * Required skills the candidate has, plus the ones they are missing.
     *
     * <h2>Where the skill list comes from</h2>
     *
     * <p>The normalised {@code job_skills} / {@code candidate_skills} rows are
     * preferred, because they are what the database guarantees is consistent:
     * unique-constrained, deduplicated and indexed. When those rows are absent
     * — a posting written before the V3 backfill, or an entity constructed in
     * a unit test with no session — the legacy comma string is normalised on
     * the fly.</p>
     *
     * <p>Both routes produce the <i>same keys</i>, because both end at
     * {@link SkillNormalizer}, which is exactly why the fallback is safe
     * rather than a second, subtly different comparison. The display text
     * stays the raw input on the fallback path so the explanation the
     * candidate sees reads "Spring Boot", the way the recruiter typed it.</p>
     */
    private void scoreSkills(CandidateProfile candidate, Job job, MatchResult result) {
        Map<String, String> required = jobSkillMap(job);
        Set<String> ownedKeys = candidateSkillKeys(candidate);

        List<String> matched = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (Map.Entry<String, String> skill : required.entrySet()) {
            (ownedKeys.contains(skill.getKey()) ? matched : missing).add(skill.getValue());
        }
        result.setMatchedSkills(matched);
        result.setMissingSkills(missing);

        // A job that lists no skills asks for nothing, so there is nothing to
        // measure — not a free 100.
        if (!required.isEmpty()) {
            result.setSkillsScore(percent(matched.size(), required.size()));
        }
    }

    /**
     * The posting's required skills as {@code canonicalKey -> display label}.
     *
     * <p>A map rather than two parallel lists so a key can never be matched
     * against the wrong label — the failure mode that would otherwise show a
     * candidate "matched: SQL" when they actually matched "SAS".</p>
     */
    private static Map<String, String> jobSkillMap(Job job) {
        Map<String, String> skills = new LinkedHashMap<>();
        Set<Skill> normalised = job.getSkillSet();
        if (normalised != null && !normalised.isEmpty()) {
            for (Skill skill : normalised) {
                skills.put(skill.getNormalised(), skill.getName());
            }
            return skills;
        }
        for (String part : splitSkills(job.getRequiredSkills())) {
            String key = SkillNormalizer.canonical(part);
            if (key != null) {
                skills.putIfAbsent(key, part);
            }
        }
        return skills;
    }

    /** The candidate's skills as canonical keys — see {@link #jobSkillMap}. */
    private static Set<String> candidateSkillKeys(CandidateProfile candidate) {
        Set<Skill> normalised = candidate.getSkillSet();
        if (normalised != null && !normalised.isEmpty()) {
            Set<String> keys = new LinkedHashSet<>();
            for (Skill skill : normalised) {
                keys.add(skill.getNormalised());
            }
            return keys;
        }
        return new LinkedHashSet<>(SkillNormalizer.splitAll(splitSkills(candidate.getSkills())));
    }

    /**
     * Years of experience against the posting's requirement. Falling short
     * scores proportionally rather than flat-zero, so "2 of 3 years" is
     * visibly closer than "0 of 3".
     */
    private void scoreExperience(CandidateProfile candidate, Job job, MatchResult result) {
        Integer required = job.getExperienceRequired();
        Integer actual = candidate.getExperienceYears();
        if (required == null || actual == null) {
            return;
        }
        boolean enough = actual >= required;
        int score = enough ? 100 : (required <= 0 ? 100 : percent(actual, required));
        result.setExperienceScore(score);
        result.setExperienceMatch(enough);
    }

    /** Text comparison: {@code "Pune"} matches {@code "Pune, Maharashtra"}. */
    private void scoreLocation(CandidateProfile candidate, Job job, MatchResult result) {
        String wanted = candidate.getLocation();
        String offered = job.getLocation();
        if (isBlank(wanted) || isBlank(offered)) {
            return;
        }
        boolean match = compatible(wanted, offered);
        result.setLocationScore(match ? 100 : 0);
        result.setLocationMatch(match);
    }

    /**
     * Does the offer reach the candidate's expectation?
     *
     * <p>Offer entirely above the wanted band scores 100 (asking less than
     * the job pays is not a problem); partial overlap scores the covered
     * share of the band; an offer below the expectation scores proportionally
     * to how far it gets.</p>
     */
    private void scoreSalary(CandidateProfile candidate, Job job, MatchResult result) {
        Optional<SalaryRange> offer = SalaryRange.parse(job.getSalaryRange());
        BigDecimal wantMin = candidate.getExpectedSalaryMin();
        if (offer.isEmpty() || wantMin == null) {
            return;
        }
        BigDecimal wantMax = candidate.getExpectedSalaryMax() != null
                ? candidate.getExpectedSalaryMax()
                : wantMin;
        if (wantMin.signum() <= 0) {
            return;
        }

        BigDecimal offerMin = offer.get().getMinLpa();
        BigDecimal offerMax = offer.get().getMaxLpa();

        int score;
        if (wantMax.compareTo(offerMin) <= 0) {
            score = 100;
        } else if (wantMin.compareTo(offerMax) > 0) {
            score = ratioPercent(offerMax, wantMin);
        } else {
            BigDecimal width = wantMax.subtract(wantMin);
            if (width.signum() == 0) {
                score = 100;
            } else {
                BigDecimal overlap = wantMax.min(offerMax).subtract(wantMin.max(offerMin));
                score = ratioPercent(overlap, width);
            }
        }

        result.setSalaryScore(clamp(score));
        result.setSalaryMatch(offerMax.compareTo(wantMin) >= 0);
    }

    private void scoreWorkMode(CandidateProfile candidate, Job job, MatchResult result) {
        WorkMode preferred = candidate.getPreferredWorkMode();
        WorkMode offered = job.getWorkMode();
        if (preferred == null || offered == null) {
            return;
        }
        boolean match = preferred.satisfies(offered);
        result.setWorkModeScore(match ? 100 : 0);
        result.setWorkModeMatch(match);
    }

    /* ------------------------------- weighting ---------------------------- */

    /**
     * Weighted mean over the evaluable components only, each component's
     * weight divided by the total weight of components that exist.
     */
    private int weightedAverage(MatchResult result) {
        Map<String, Double> available = new LinkedHashMap<>();
        if (result.getSkillsScore() != null) {
            available.put("skills", WEIGHT_SKILLS);
        }
        if (result.getExperienceScore() != null) {
            available.put("experience", WEIGHT_EXPERIENCE);
        }
        if (result.getLocationScore() != null) {
            available.put("location", WEIGHT_LOCATION);
        }
        if (result.getSalaryScore() != null) {
            available.put("salary", WEIGHT_SALARY);
        }
        if (result.getWorkModeScore() != null) {
            available.put("workMode", WEIGHT_WORK_MODE);
        }
        if (available.isEmpty()) {
            return 0;
        }

        double totalWeight = available.values().stream().mapToDouble(Double::doubleValue).sum();
        double weighted = 0;
        for (Map.Entry<String, Double> entry : available.entrySet()) {
            weighted += entry.getValue() * scoreOf(result, entry.getKey());
        }
        // Component scores are already 0–100, so the weighted mean of them is
        // the final percentage — no further scaling (scaling here would push
        // every non-trivial match to the 100 clamp).
        return clamp((int) Math.round(weighted / totalWeight));
    }

    private int scoreOf(MatchResult result, String component) {
        return switch (component) {
            case "skills" -> result.getSkillsScore();
            case "experience" -> result.getExperienceScore();
            case "location" -> result.getLocationScore();
            case "salary" -> result.getSalaryScore();
            default -> result.getWorkModeScore();
        };
    }

    /**
     * Each component's share of the final score as a whole percent, corrected
     * with the largest-remainder method so the shares always add up to 100
     * (a breakdown that sums to 97 reads as a bug).
     */
    private Map<String, Integer> shareOfTotal(MatchResult result) {
        Map<String, Double> available = new LinkedHashMap<>();
        if (result.getSkillsScore() != null) {
            available.put("skills", WEIGHT_SKILLS);
        }
        if (result.getExperienceScore() != null) {
            available.put("experience", WEIGHT_EXPERIENCE);
        }
        if (result.getLocationScore() != null) {
            available.put("location", WEIGHT_LOCATION);
        }
        if (result.getSalaryScore() != null) {
            available.put("salary", WEIGHT_SALARY);
        }
        if (result.getWorkModeScore() != null) {
            available.put("workMode", WEIGHT_WORK_MODE);
        }
        if (available.isEmpty()) {
            return Map.of();
        }

        double total = available.values().stream().mapToDouble(Double::doubleValue).sum();
        Map<String, Integer> shares = new LinkedHashMap<>();
        int assigned = 0;
        for (Map.Entry<String, Double> entry : available.entrySet()) {
            int share = (int) Math.floor((entry.getValue() / total) * 100);
            shares.put(entry.getKey(), share);
            assigned += share;
        }
        // Hand the rounding remainder to the largest component.
        String largest = available.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElseThrow();
        shares.put(largest, shares.get(largest) + (100 - assigned));
        return shares;
    }

    /* -------------------------------- helpers ----------------------------- */

    private static List<String> splitSkills(String raw) {
        if (isBlank(raw)) {
            return List.of();
        }
        List<String> skills = new ArrayList<>();
        for (String part : raw.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                skills.add(trimmed);
            }
        }
        return skills;
    }

    private static boolean compatible(String one, String other) {
        String a = one.trim().toLowerCase(Locale.ROOT);
        String b = other.trim().toLowerCase(Locale.ROOT);
        return a.equals(b) || a.contains(b) || b.contains(a);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static int percent(int part, int whole) {
        if (whole <= 0) {
            return 100;
        }
        return clamp((int) Math.round((part / (double) whole) * 100));
    }

    private static int ratioPercent(BigDecimal numerator, BigDecimal denominator) {
        if (denominator.signum() <= 0) {
            return 0;
        }
        return clamp(numerator.divide(denominator, 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100))
                .setScale(0, RoundingMode.HALF_UP)
                .intValue());
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(100, value));
    }
}
