package com.example.smarthire.enums;

/**
 * Where the work happens.
 *
 * <p>Stored as a string enum so it can be indexed and filtered, and so a
 * future {@code HYBRID} rule change never requires a schema migration. A
 * candidate's {@code ANY} preference matches every job; a job's {@code ANY}
 * (or a missing value) is treated as "not specified", which makes the
 * work-mode component of the match score unavailable rather than a guess.</p>
 */
public enum WorkMode {
    ON_SITE,
    HYBRID,
    REMOTE,
    ANY;

    /**
     * @return {@code true} when this preference is satisfied by {@code offered}.
     *         {@code ANY} matches everything; otherwise the values must agree.
     */
    public boolean satisfies(WorkMode offered) {
        if (offered == null) {
            return false;
        }
        return this == ANY || offered == ANY || this == offered;
    }
}
