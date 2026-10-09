package com.example.smarthire.service;

import com.example.smarthire.dto.response.MatchResult;
import com.example.smarthire.entity.CandidateProfile;
import com.example.smarthire.entity.Job;
import com.example.smarthire.enums.WorkMode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The scoring engine's contract.
 *
 * <p>These tests are the specification for the weights (50/20/10/10/10) and,
 * more importantly, for the rule that decides everything else: <b>a component
 * the product cannot evaluate is excluded, never guessed.</b> An empty
 * optional field must not drag a candidate's score down, and a component must
 * never be invented — both failure modes are silent and would otherwise ship
 * as a number nobody can explain.</p>
 */
class MatchingServiceTest {

    private final MatchingService service = new MatchingService();

    /* ------------------------------- skills -------------------------------- */

    @Nested
    class Skills {

        @Test
        @DisplayName("a full skill match scores 100 and reports no gaps")
        void fullMatch() {
            MatchResult result = service.match(candidate("java, spring boot", 3), job("Java, Spring Boot", 2));

            assertThat(result.getSkillsScore()).isEqualTo(100);
            assertThat(result.getMatchedSkills()).containsExactly("Java", "Spring Boot");
            assertThat(result.getMissingSkills()).isEmpty();
        }

        @Test
        @DisplayName("skills the candidate lacks are named, not hidden behind a number")
        void missingSkillsAreListed() {
            MatchResult result = service.match(candidate("java", 3), job("Java, Spring, Kubernetes", 2));

            assertThat(result.getSkillsScore()).isEqualTo(33);
            assertThat(result.getMatchedSkills()).containsExactly("Java");
            assertThat(result.getMissingSkills()).containsExactly("Spring", "Kubernetes");
        }

        @Test
        @DisplayName("matching is case- and whitespace-insensitive")
        void comparisonIsNormalised() {
            MatchResult result = service.match(candidate("  JAVA , sql ", 3), job("java,SQL", 2));

            assertThat(result.getSkillsScore()).isEqualTo(100);
        }

        @Test
        @DisplayName("a posting that asks for no skills is not a free 100")
        void noRequiredSkillsIsNotEvaluable() {
            MatchResult result = service.match(candidate("java", 3), job("", 2));

            assertThat(result.getSkillsScore()).isNull();
            assertThat(result.getMissingSkills()).isEmpty();
        }

        @Test
        @DisplayName("a candidate with no listed skills scores 0 on a job that asks for some")
        void noCandidateSkillsScoresZero() {
            MatchResult result = service.match(candidate("", 3), job("Java", 2));

            assertThat(result.getSkillsScore()).isZero();
        }
    }

    /* ----------------------------- experience ------------------------------ */

    @Nested
    class Experience {

        @Test
        @DisplayName("meeting the requirement scores 100")
        void requirementMet() {
            MatchResult result = service.match(candidate("java", 5), job("Java", 3));

            assertThat(result.getExperienceScore()).isEqualTo(100);
            assertThat(result.getExperienceMatch()).isTrue();
        }

        @Test
        @DisplayName("falling short scores proportionally, so 1 of 3 years is closer than 0 of 3")
        void shortfallIsProportional() {
            assertThat(service.match(candidate("java", 1), job("Java", 3)).getExperienceScore()).isEqualTo(33);
            assertThat(service.match(candidate("java", 0), job("Java", 3)).getExperienceScore()).isZero();
        }

        @Test
        @DisplayName("a posting with no stated requirement is excluded from the score")
        void noStatedRequirementIsExcluded() {
            MatchResult result = service.match(candidate("java", 5), job("Java", null));

            assertThat(result.getExperienceScore()).isNull();
            assertThat(result.getExperienceMatch()).isNull();
        }
    }

    /* ------------------------- components & renormalisation ----------------- */

    @Nested
    class Weights {

        @Test
        @DisplayName("a candidate without location, salary or work mode loses those weights, not points")
        void unavailableComponentsAreExcluded() {
            MatchResult result = service.match(candidate("java, spring", 3), job("Java, Spring", 2));

            assertThat(result.getLocationScore()).isNull();
            assertThat(result.getLocationMatch()).isNull();
            assertThat(result.getSalaryScore()).isNull();
            assertThat(result.getWorkModeScore()).isNull();

            // Only skills and experience exist, so all 100% of the weight is theirs.
            assertThat(result.getWeights()).containsOnlyKeys("skills", "experience");
            assertThat(result.getWeights().values().stream().mapToInt(Integer::intValue).sum()).isEqualTo(100);
        }

        @Test
        @DisplayName("weights always add up to exactly 100 — no rounding drift in the breakdown")
        void weightsSumToOneHundred() {
            CandidateProfile candidate = candidate("java, spring, docker, sql", 4);
            candidate.setLocation("Pune");
            candidate.setPreferredWorkMode(WorkMode.HYBRID);
            candidate.setExpectedSalaryMin(new BigDecimal("15"));
            candidate.setExpectedSalaryMax(new BigDecimal("20"));

            Job job = job("Java, Spring", 2);
            job.setLocation("Pune, Maharashtra");
            job.setWorkMode(WorkMode.HYBRID);
            job.setSalaryRange("18-22 LPA");

            MatchResult result = service.match(candidate, job);

            assertThat(result.getWeights()).containsOnlyKeys(
                    "skills", "experience", "location", "salary", "workMode");
            assertThat(result.getWeights().values().stream().mapToInt(Integer::intValue).sum()).isEqualTo(100);
        }

        @Test
        @DisplayName("with nothing evaluable the score is 0, not a fabricated default")
        void nothingEvaluableScoresZero() {
            MatchResult result = service.match(candidate("", null), job("", null));

            assertThat(result.getScore()).isZero();
            assertThat(result.getWeights()).isEmpty();
        }

        @Test
        @DisplayName("a perfect match across every component scores 100")
        void perfectMatchScoresOneHundred() {
            CandidateProfile candidate = candidate("java, spring", 5);
            candidate.setLocation("Pune");
            candidate.setPreferredWorkMode(WorkMode.REMOTE);
            candidate.setExpectedSalaryMin(new BigDecimal("10"));
            candidate.setExpectedSalaryMax(new BigDecimal("15"));

            Job job = job("java, spring", 3);
            job.setLocation("Pune");
            job.setWorkMode(WorkMode.REMOTE);
            job.setSalaryRange("20-30 LPA");

            MatchResult result = service.match(candidate, job);

            assertThat(result.getScore()).isEqualTo(100);
        }
    }

    /* -------------------------------- location ----------------------------- */

    @Nested
    class Location {

        @Test
        @DisplayName("a city name contained in the posting's location still matches")
        void partialNamesMatch() {
            MatchResult result = service.match(candidateWithLocation("Pune"), jobAt("Pune, Maharashtra"));

            assertThat(result.getLocationScore()).isEqualTo(100);
            assertThat(result.getLocationMatch()).isTrue();
        }

        @Test
        @DisplayName("different cities score 0 rather than being ignored")
        void differentCitiesScoreZero() {
            MatchResult result = service.match(candidateWithLocation("Delhi"), jobAt("Pune"));

            assertThat(result.getLocationScore()).isZero();
            assertThat(result.getLocationMatch()).isFalse();
        }

        @Test
        @DisplayName("a candidate who never said where they live is not penalised")
        void unspecifiedLocationIsExcluded() {
            MatchResult result = service.match(candidate("java", 3), jobAt("Pune"));

            assertThat(result.getLocationScore()).isNull();
            assertThat(result.getLocationMatch()).isNull();
        }
    }

    /* --------------------------------- salary ------------------------------ */

    @Nested
    class Salary {

        @Test
        @DisplayName("an offer above the expected band scores 100")
        void offerAboveExpectation() {
            MatchResult result = service.match(candidateWithSalary("10", "12"), jobPaying("20-30 LPA"));

            assertThat(result.getSalaryScore()).isEqualTo(100);
            assertThat(result.getSalaryMatch()).isTrue();
        }

        @Test
        @DisplayName("an offer below the expectation scores by how far it gets")
        void offerBelowExpectation() {
            MatchResult result = service.match(candidateWithSalary("40", "50"), jobPaying("20-30 LPA"));

            // 30 offered against a 40 minimum -> three quarters of the way there.
            assertThat(result.getSalaryScore()).isEqualTo(75);
            assertThat(result.getSalaryMatch()).isFalse();
        }

        @Test
        @DisplayName("a free-text salary nobody can parse removes the component instead of guessing")
        void unparseableSalaryIsExcluded() {
            MatchResult result = service.match(candidateWithSalary("10", "12"), jobPaying("Competitive"));

            assertThat(result.getSalaryScore()).isNull();
            assertThat(result.getSalaryMatch()).isNull();
        }

        @Test
        @DisplayName("a candidate with no expectation removes the component")
        void noExpectationIsExcluded() {
            MatchResult result = service.match(candidate("java", 3), jobPaying("20-30 LPA"));

            assertThat(result.getSalaryScore()).isNull();
        }
    }

    /* ------------------------------- work mode ----------------------------- */

    /** Named to avoid shadowing the {@code WorkMode} enum it exercises. */
    @Nested
    class ModeMatching {

        @Test
        @DisplayName("an ON_SITE candidate does not match a REMOTE posting")
        void mismatch() {
            CandidateProfile candidate = candidate("java", 3);
            candidate.setPreferredWorkMode(WorkMode.ON_SITE);
            Job job = job("Java", 2);
            job.setWorkMode(WorkMode.REMOTE);

            MatchResult result = service.match(candidate, job);

            assertThat(result.getWorkModeScore()).isZero();
            assertThat(result.getWorkModeMatch()).isFalse();
        }

        @Test
        @DisplayName("an ANY preference matches whatever is offered")
        void anyMatchesEverything() {
            CandidateProfile candidate = candidate("java", 3);
            candidate.setPreferredWorkMode(WorkMode.ANY);
            Job job = job("Java", 2);
            job.setWorkMode(WorkMode.ON_SITE);

            assertThat(service.match(candidate, job).getWorkModeMatch()).isTrue();
        }

        @Test
        @DisplayName("a posting that states no work mode removes the component")
        void unstatedWorkModeIsExcluded() {
            CandidateProfile candidate = candidate("java", 3);
            candidate.setPreferredWorkMode(WorkMode.REMOTE);

            MatchResult result = service.match(candidate, job("Java", 2));

            assertThat(result.getWorkModeScore()).isNull();
        }
    }

    /* ------------------------------ aggregation ---------------------------- */

    @Test
    @DisplayName("the headline score is the weighted mean of the components that exist")
    void scoreIsWeightedOverAvailableComponents() {
        // skills 50/70 of the weight, experience 20/70.
        // 50% skills + 100% experience -> (0.5*50 + 0.2*100) / 0.7 = 64.28...
        MatchResult result = service.match(candidate("java", 3), job("Java, Spring", 2));

        assertThat(result.getSkillsScore()).isEqualTo(50);
        assertThat(result.getExperienceScore()).isEqualTo(100);
        assertThat(result.getScore()).isEqualTo(64);
    }

    /* ------------------------------- fixtures ------------------------------- */

    private CandidateProfile candidate(String skills, Integer experienceYears) {
        CandidateProfile candidate = new CandidateProfile();
        candidate.setFullName("Test Candidate");
        candidate.setSkills(skills);
        candidate.setExperienceYears(experienceYears);
        return candidate;
    }

    private CandidateProfile candidateWithLocation(String location) {
        CandidateProfile candidate = candidate("java", 3);
        candidate.setLocation(location);
        return candidate;
    }

    private CandidateProfile candidateWithSalary(String min, String max) {
        CandidateProfile candidate = candidate("java", 3);
        candidate.setExpectedSalaryMin(new BigDecimal(min));
        candidate.setExpectedSalaryMax(new BigDecimal(max));
        return candidate;
    }

    private Job job(String requiredSkills, Integer experienceRequired) {
        Job job = new Job();
        job.setTitle("Backend Engineer");
        job.setRequiredSkills(requiredSkills);
        job.setExperienceRequired(experienceRequired);
        return job;
    }

    private Job jobAt(String location) {
        Job job = job("java", 2);
        job.setLocation(location);
        return job;
    }

    private Job jobPaying(String salaryRange) {
        Job job = job("java", 2);
        job.setSalaryRange(salaryRange);
        return job;
    }
}
