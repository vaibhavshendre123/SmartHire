package com.example.smarthire.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses the free-text {@code salaryRange} column into comparable bounds.
 *
 * <p>Recruiters type salary the way they write it on a poster: {@code 20-30
 * LPA}, {@code ₹8,00,000 - 12,00,000}, {@code 10-15 lakhs}, {@code 12 LPA}.
 * The match engine needs numbers, not prose, and the product must not require
 * a schema change before salary can be scored — so the display string is the
 * single source of truth and this parser is the only place that interprets it.</p>
 *
 * <p>Unit rules, applied in order:</p>
 * <ol>
 *   <li>{@code LPA} / {@code lakh} in the text → the numbers are lakhs
 *       per annum already.</li>
 *   <li>Otherwise a number ≥ 100,000 → an absolute annual rupee amount.</li>
 *   <li>Otherwise a number ≥ 10,000 → a monthly rupee amount, annualised.</li>
 *   <li>Otherwise → lakhs per annum ({@code "20-30"}).</li>
 * </ol>
 *
 * <p>Anything unparseable — {@code "Competitive"}, {@code "Negotiable"},
 * {@code null} — returns {@link Optional#empty()} so the scoring code can
 * drop the salary component instead of inventing one.</p>
 */
public final class SalaryRange {

    /** One lakh in rupees. */
    private static final BigDecimal LAKH = BigDecimal.valueOf(100_000);

    private static final Pattern NUMBER = Pattern.compile("(\\d[\\d,]*(?:\\.\\d+)?)");

    private final BigDecimal minLpa;
    private final BigDecimal maxLpa;

    private SalaryRange(BigDecimal minLpa, BigDecimal maxLpa) {
        this.minLpa = minLpa;
        this.maxLpa = maxLpa;
    }

    public BigDecimal getMinLpa() {
        return minLpa;
    }

    public BigDecimal getMaxLpa() {
        return maxLpa;
    }

    /**
     * @param text free-text salary, may be {@code null}
     * @return the bounds in lakhs per annum, or empty when the text carries no
     *         usable numbers
     */
    public static Optional<SalaryRange> parse(String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        List<BigDecimal> values = numbers(text);
        if (values.isEmpty()) {
            return Optional.empty();
        }

        boolean declaredLakhs = declaresLakhs(text);
        BigDecimal min = convert(values.get(0), declaredLakhs);
        BigDecimal max = values.size() > 1 ? convert(values.get(1), declaredLakhs) : min;

        if (max.compareTo(min) < 0) {
            BigDecimal swap = min;
            min = max;
            max = swap;
        }
        return Optional.of(new SalaryRange(scale(min), scale(max)));
    }

    /** "20-30" yields [20, 30] — enough to score an overlap against. */
    private static List<BigDecimal> numbers(String text) {
        Matcher matcher = NUMBER.matcher(text);
        List<BigDecimal> found = new ArrayList<>(2);
        while (matcher.find()) {
            found.add(new BigDecimal(matcher.group(1).replace(",", "")));
        }
        return found;
    }

    private static boolean declaresLakhs(String text) {
        String folded = text.toLowerCase(Locale.ROOT);
        return folded.contains("lpa") || folded.contains("lakh") || folded.contains("lac");
    }

    private static BigDecimal convert(BigDecimal value, boolean declaredLakhs) {
        if (declaredLakhs) {
            return value;
        }
        if (value.compareTo(BigDecimal.valueOf(100_000)) >= 0) {
            return value.divide(LAKH, 4, RoundingMode.HALF_UP);
        }
        if (value.compareTo(BigDecimal.valueOf(10_000)) >= 0) {
            // Monthly rupees: annualise before converting to lakhs.
            return value.multiply(BigDecimal.valueOf(12)).divide(LAKH, 4, RoundingMode.HALF_UP);
        }
        return value;
    }

    private static BigDecimal scale(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
