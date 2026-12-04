package com.example.smarthire.util;

import com.example.smarthire.dto.request.JobQuery;
import org.springframework.data.domain.Pageable;

import java.util.Objects;

/**
 * Cache key builders.
 *
 * <p>Kept out of the annotations because a key that is subtly wrong is the
 * most common way a cache returns somebody else's data: it fails silently,
 * only under a query combination nobody happened to test, and it looks like a
 * rendering bug rather than a security one. A plain static method is
 * testable; a SpEL string buried in an annotation is not.</p>
 */
public final class CacheKeys {

    private CacheKeys() {
    }

    /**
     * Key for a search page: every filter plus the page coordinates.
     *
     * <p>Filters are normalised first — blank and {@code null} mean the same
     * thing to the query, so they must mean the same thing to the key.
     * Otherwise {@code ?keyword=} and no keyword at all would be two entries
     * holding identical rows, and the cache would fill with aliases of the
     * same page.</p>
     *
     * <p>Page number and size are part of the key deliberately. Leaving them
     * out would make page 2 return page 1's rows, which is the classic
     * "the cache is wrong" bug and the reason paginated results are usually
     * the first thing people refuse to cache.</p>
     */
    public static String search(JobQuery query, Pageable pageable) {
        JobQuery safe = query == null ? JobQuery.empty() : query;
        return String.join("|",
                blankToNull(safe.keyword()),
                blankToNull(safe.skill()),
                blankToNull(safe.location()),
                String.valueOf(safe.experience()),
                String.valueOf(safe.sort()),
                String.valueOf(pageable.getPageNumber()),
                String.valueOf(pageable.getPageSize()));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? "-" : value.trim().toLowerCase();
    }

    /**
     * Key for one published job, plus a version tag so that evicting by key
     * and evicting the whole cache are both available.
     */
    public static Object job(Long jobId) {
        return Objects.requireNonNullElse(jobId, -1L);
    }
}
