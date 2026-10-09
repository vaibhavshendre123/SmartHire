package com.example.smarthire.enums;

/**
 * Ordering options for job listings.
 *
 * <p>Sort values reach the API as a query parameter, so this enum doubles as
 * the allow-list: an unknown value fails to bind and is rejected as a 400
 * before any query is built. Field names never come from user input, which is
 * what keeps sorting injectable-proof.</p>
 */
public enum JobSort {

    /** Newest posting first — the default everywhere. */
    NEWEST,

    /** Oldest first, for "what has been open the longest" views. */
    OLDEST,

    /**
     * Title match, then required-skill match, then company match, then
     * recency. Only meaningful when a keyword was supplied; without one it
     * behaves like {@link #NEWEST}.
     */
    RELEVANT
}
