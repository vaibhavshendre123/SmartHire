package com.example.smarthire.util;

import java.util.Locale;

/**
 * Builds SQL {@code LIKE} "contains" patterns from user input.
 *
 * <p>{@code %} and {@code _} are wildcards in SQL {@code LIKE}. Left
 * unescaped, a search for {@code "100%"} matches every row, and a search for
 * {@code "_"} matches every row whose skill list is at least one character
 * long — turning a search box into a full-table scan with surprising
 * results. The backslash is escaped first so that escaping is itself not
 * escapable; callers pass {@code '\\'} as the LIKE escape character.</p>
 *
 * <p>Kept in one place because the same rule must hold for the keyword, skill
 * and location filters — and because it can then be tested without a
 * database.</p>
 */
public final class LikePatterns {

    private LikePatterns() {
    }

    /**
     * @param raw user-supplied fragment; {@code null}/blank means "match
     *            everything"
     * @return a lowercased {@code %value%} pattern with wildcards escaped
     */
    public static String contains(String raw) {
        if (raw == null || raw.isBlank()) {
            return "%";
        }
        String escaped = raw.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
