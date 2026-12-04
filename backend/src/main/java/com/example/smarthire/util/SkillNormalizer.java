package com.example.smarthire.util;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Turns arbitrary human-written skill text into canonical, comparable skills.
 *
 * <h2>Why one function owns this</h2>
 *
 * <p>Before this existed, splitting and case-folding lived inside
 * {@code MatchingService}, while profile saving did its own thing, and the
 * two only agreed by coincidence. Any normalisation rule — collapsing
 * whitespace, dropping a stray comma — had to be added twice and would
 * silently diverge the moment it was added once. Everything that reads or
 * writes skills now goes through here, so there is exactly one definition of
 * "the same skill".</p>
 *
 * <h2>What the rules are</h2>
 *
 * <ol>
 *   <li>Split on commas — the separator the legacy columns already use.</li>
 *   <li>Trim each part and drop empties (so {@code "a,,b"} is two skills, not
 *       three with a blank one in the middle).</li>
 *   <li>Collapse internal runs of whitespace, so {@code "spring   boot"}
 *       and {@code "spring boot"} are the same key.</li>
 *   <li>Lower-case using {@link Locale#ROOT}.</li>
 * </ol>
 *
 * <p><b>Why {@code Locale.ROOT} and not the default locale.</b>
 * {@code String.toLowerCase()} without a locale uses the JVM default, and on
 * a Turkish machine {@code "I".toLowerCase()} returns {@code "ı"} (dotless i),
 * not {@code "i"}. A skill named "CI" would then fail to match "ci", and the
 * bug would appear only on that one laptop — the classic locale-dependent
 * comparison failure, and one that no test on an English machine would ever
 * catch.</p>
 *
 * <p>This class has no Spring and no database on purpose: it is a pure
 * function, so it can be exhaustively unit-tested and reused from a migration,
 * a service, or a one-off script without booting anything.</p>
 */
public final class SkillNormalizer {

    /** Upper bound matching the {@code skills} column width in the migration. */
    public static final int MAX_LENGTH = 120;

    private SkillNormalizer() {
    }

    /**
     * The canonical key for a single skill fragment.
     *
     * @return the key, or {@code null} when the input is blank — callers must
     *         treat null as "not a skill" rather than storing an empty row
     */
    public static String canonical(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String collapsed = raw.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        if (collapsed.isEmpty()) {
            return null;
        }
        // A skill longer than the column is not truncated silently: it would
        // become a different, colliding key. Rejected instead, by the caller.
        return collapsed;
    }

    /**
     * Splits a comma-separated value into distinct canonical keys, in
     * first-seen order.
     *
     * <p>Order is preserved through {@link LinkedHashSet} so that a repeated
     * normalisation is stable and diff-friendly rather than depending on hash
     * iteration order.</p>
     *
     * <p>Duplicates are removed here rather than left to the database: the
     * same skill written twice in one field is a data-entry artifact, not a
     * meaningful second requirement.</p>
     */
    public static List<String> split(String commaSeparated) {
        if (commaSeparated == null || commaSeparated.isBlank()) {
            return List.of();
        }
        Set<String> keys = new LinkedHashSet<>();
        for (String part : commaSeparated.split(",")) {
            String key = canonical(part);
            if (key != null) {
                keys.add(key);
            }
        }
        return List.copyOf(keys);
    }

    /** {@link #split} over an existing collection of fragments. */
    public static List<String> splitAll(Collection<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        Set<String> keys = new LinkedHashSet<>();
        for (String part : raw) {
            String key = canonical(part);
            if (key != null) {
                keys.add(key);
            }
        }
        return List.copyOf(keys);
    }

    /**
     * The display form for a key — used when creating a skill row for the
     * first time and there is nothing better to show yet.
     *
     * <p>Capitalisation is deliberately minimal rather than clever: title-casing
     * would render "javascript" as "Javascript" (wrong) and "c#" as "C#" only
     * with a special case. Splitting on spaces and upper-casing the whole token
     * gives "spring boot" → "Spring Boot", which reads correctly for the common
     * case, and anything it gets wrong can be edited later because the display
     * column is mutable while the key is not.</p>
     */
    public static String displayFor(String key) {
        if (key == null || key.isEmpty()) {
            return "";
        }
        String[] words = key.split(" ");
        List<String> out = new ArrayList<>(words.length);
        for (String word : words) {
            out.add(word.isEmpty() ? word
                    : Character.toUpperCase(word.charAt(0)) + word.substring(1));
        }
        return String.join(" ", out);
    }

    /**
     * @throws IllegalArgumentException when any skill exceeds the column width
     */
    public static void requireFitsColumn(Collection<String> keys) {
        for (String key : keys) {
            if (key != null && key.length() > MAX_LENGTH) {
                throw new IllegalArgumentException(
                        "Skill is longer than " + MAX_LENGTH + " characters: \""
                                + key.substring(0, Math.min(key.length(), 40)) + "...\"");
            }
        }
    }
}
