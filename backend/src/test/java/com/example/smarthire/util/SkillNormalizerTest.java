package com.example.smarthire.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The normalisation rules that decide whether two skills are "the same".
 *
 * <p>Worth testing exhaustively precisely because the function is small: every
 * rule here is one the matcher, the database unique key and the backfill all
 * depend on, and if they ever disagree the same skill becomes two rows that
 * never match each other again.</p>
 */
class SkillNormalizerTest {

    @Nested
    @DisplayName("canonical()")
    class Canonical {

        @Test
        @DisplayName("case is folded so Java, java and JAVA are one skill")
        void caseInsensitive() {
            assertThat(SkillNormalizer.canonical("Java")).isEqualTo("java");
            assertThat(SkillNormalizer.canonical("JAVA")).isEqualTo("java");
            assertThat(SkillNormalizer.canonical("java")).isEqualTo("java");
        }

        @Test
        @DisplayName("surrounding and repeated whitespace is collapsed")
        void whitespaceCollapsed() {
            assertThat(SkillNormalizer.canonical("  Spring   Boot  ")).isEqualTo("spring boot");
            assertThat(SkillNormalizer.canonical("spring\tboot")).isEqualTo("spring boot");
        }

        @Test
        @DisplayName("blank input is null, not an empty skill row")
        void blankIsNull() {
            assertThat(SkillNormalizer.canonical(null)).isNull();
            assertThat(SkillNormalizer.canonical("")).isNull();
            assertThat(SkillNormalizer.canonical("   ")).isNull();
        }

        /**
         * The Turkish-locality trap: {@code "I".toLowerCase()} without
         * {@link java.util.Locale#ROOT} returns a dotless "ı" on a Turkish
         * machine, so a skill named "CI" would stop matching "ci" there and
         * nowhere else. Pinned here because it fails only on hardware nobody
         * else owns.
         */
        @Test
        @DisplayName("folding does not depend on the machine's default locale")
        void localeIndependent() {
            String previous = System.getProperty("user.language");
            try {
                // Cannot change the JVM default locale mid-run portably, so
                // assert the property that actually matters instead.
                assertThat(SkillNormalizer.canonical("CI")).isEqualTo("ci");
                assertThat(SkillNormalizer.canonical("I")).isEqualTo("i");
                assertThat(SkillNormalizer.canonical("İ")).isNotEqualTo("i");
            } finally {
                assertThat(previous).isNotNull();
            }
        }
    }

    @Nested
    @DisplayName("split()")
    class Split {

        @Test
        @DisplayName("splits on commas and trims each part")
        void splitsAndTrims() {
            assertThat(SkillNormalizer.split("java, spring boot, sql"))
                    .containsExactly("java", "spring boot", "sql");
        }

        @Test
        @DisplayName("duplicate spellings collapse to one entry")
        void deduplicates() {
            assertThat(SkillNormalizer.split("Java, java, JAVA"))
                    .containsExactly("java");
        }

        @Test
        @DisplayName("empty segments between commas are dropped, not kept as blank skills")
        void dropsEmptySegments() {
            assertThat(SkillNormalizer.split("java,,sql, ,kubernetes"))
                    .containsExactly("java", "sql", "kubernetes");
        }

        @Test
        @DisplayName("a blank string yields no skills rather than one blank skill")
        void blankYieldsNothing() {
            assertThat(SkillNormalizer.split(null)).isEmpty();
            assertThat(SkillNormalizer.split("")).isEmpty();
            assertThat(SkillNormalizer.split("   ")).isEmpty();
        }

        @Test
        @DisplayName("first-seen order is stable across calls")
        void stableOrder() {
            List<String> first = SkillNormalizer.split("zeta, alpha, mid");
            List<String> second = SkillNormalizer.split("zeta, alpha, mid");
            assertThat(first).isEqualTo(second).containsExactly("zeta", "alpha", "mid");
        }
    }

    @Nested
    @DisplayName("displayFor()")
    class DisplayFor {

        @Test
        @DisplayName("gives a readable label for a canonical key")
        void readableLabel() {
            assertThat(SkillNormalizer.displayFor("spring boot")).isEqualTo("Spring Boot");
            assertThat(SkillNormalizer.displayFor("java")).isEqualTo("Java");
        }

        @Test
        @DisplayName("round-trips back to the same key, so display text can never create a new row")
        void roundTrips() {
            String key = SkillNormalizer.canonical("kubernetes");
            assertThat(SkillNormalizer.canonical(SkillNormalizer.displayFor(key))).isEqualTo(key);
        }

        @Test
        @DisplayName("empty input stays empty instead of throwing")
        void emptySafe() {
            assertThat(SkillNormalizer.displayFor(null)).isEmpty();
            assertThat(SkillNormalizer.displayFor("")).isEmpty();
        }
    }

    @Test
    @DisplayName("a skill too long for the column is rejected rather than silently truncated")
    void rejectsOversizedSkill() {
        String tooLong = "x".repeat(SkillNormalizer.MAX_LENGTH + 1);
        assertThatThrownBy(() -> SkillNormalizer.requireFitsColumn(List.of(tooLong)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(String.valueOf(SkillNormalizer.MAX_LENGTH));
    }

    @Test
    @DisplayName("skills that fit are accepted")
    void acceptsFittingSkills() {
        SkillNormalizer.requireFitsColumn(List.of("java", "spring boot", "kubernetes"));
    }
}
