package com.example.smarthire.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Free-text salary parsing.
 *
 * <p>Recruiters type salary the way they write it on a poster, and the match
 * engine needs comparable numbers. Every unit rule and every "this is not a
 * salary" case is pinned here, because a misread unit would silently shift
 * every candidate's salary component — the failure mode nobody notices.</p>
 */
class SalaryRangeTest {

    @Test
    @DisplayName("20-30 LPA is read as lakhs per annum")
    void explicitLpa() {
        SalaryRange range = SalaryRange.parse("20-30 LPA").orElseThrow();

        assertThat(range.getMinLpa()).isEqualByComparingTo("20");
        assertThat(range.getMaxLpa()).isEqualByComparingTo("30");
    }

    @Test
    @DisplayName("lakhs with commas is read the same way")
    void lakhsWithCommas() {
        SalaryRange range = SalaryRange.parse("8,00,000 - 12,00,000").orElseThrow();

        assertThat(range.getMinLpa()).isEqualByComparingTo("8");
        assertThat(range.getMaxLpa()).isEqualByComparingTo("12");
    }

    @Test
    @DisplayName("a bare 20-30 (no unit) is read as lakhs")
    void bareNumbersAreLakhs() {
        SalaryRange range = SalaryRange.parse("20-30").orElseThrow();

        assertThat(range.getMinLpa()).isEqualByComparingTo("20");
        assertThat(range.getMaxLpa()).isEqualByComparingTo("30");
    }

    @Test
    @DisplayName("a single figure describes a point, not a band")
    void singleFigure() {
        SalaryRange range = SalaryRange.parse("12 LPA").orElseThrow();

        assertThat(range.getMinLpa()).isEqualByComparingTo("12");
        assertThat(range.getMaxLpa()).isEqualByComparingTo("12");
    }

    @Test
    @DisplayName("bounds given the wrong way round are corrected, not returned inverted")
    void reversedBoundsAreSorted() {
        SalaryRange range = SalaryRange.parse("30-20 LPA").orElseThrow();

        assertThat(range.getMinLpa()).isEqualByComparingTo("20");
        assertThat(range.getMaxLpa()).isEqualByComparingTo("30");
    }

    @Test
    @DisplayName("monthly rupees are annualised before being converted")
    void monthlyRupeesAreAnnualised() {
        SalaryRange range = SalaryRange.parse("50000-70000").orElseThrow();

        // 50k/month * 12 = 6,00,000 = 6 LPA
        assertThat(range.getMinLpa()).isEqualByComparingTo("6");
        assertThat(range.getMaxLpa()).isEqualByComparingTo("8.40");
    }

    @Test
    @DisplayName("prose that carries no numbers yields nothing to score")
    void unparseable() {
        assertThat(SalaryRange.parse("Competitive")).isEmpty();
        assertThat(SalaryRange.parse("Negotiable")).isEmpty();
        assertThat(SalaryRange.parse("")).isEmpty();
        assertThat(SalaryRange.parse(null)).isEmpty();
    }

    @Test
    @DisplayName("the same input parses deterministically")
    void deterministic() {
        Optional<SalaryRange> first = SalaryRange.parse("₹15-18 LPA");
        Optional<SalaryRange> second = SalaryRange.parse("₹15-18 LPA");

        assertThat(first).isPresent();
        assertThat(first.get().getMinLpa()).isEqualByComparingTo(second.get().getMinLpa());
    }
}
