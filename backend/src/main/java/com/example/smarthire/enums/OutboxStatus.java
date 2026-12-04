package com.example.smarthire.enums;

/**
 * Lifecycle of a queued notification.
 *
 * <p>Stored as a VARCHAR(64) rather than a native MySQL ENUM, like every
 * other status column in this schema (see V1 for the full argument): a native
 * ENUM must be re-declared by DDL whenever a constant is added, and a missed
 * ALTER shows up as "Data truncated for column status" at write time — a 500
 * that no unit test sees.</p>
 */
public enum OutboxStatus {

    /** Committed, not yet attempted. */
    PENDING,

    /** Handed to the SMTP server successfully. Terminal. */
    SENT,

    /**
     * Gave up after the attempt budget, or a permanent failure (bad address).
     * Terminal: leaving it PENDING would retry forever and keep a permanently
     * broken recipient in the poll set for as long as the table exists.
     */
    FAILED
}
