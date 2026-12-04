package com.example.smarthire.enums;

/**
 * The kind of role an experience entry describes.
 *
 * <p>Stored as VARCHAR(64) rather than a native MySQL ENUM for the same
 * reason as every other type column in this schema (see V1): a native ENUM
 * must be re-declared by DDL to add a value, and a missed ALTER surfaces as
 * "Data truncated" at write time — a 500 that no unit test will see.</p>
 */
public enum ExperienceType {

    /** A fixed-term placement, usually while studying. */
    INTERNSHIP,

    /** Permanent, full-time employment. */
    FULL_TIME,

    /** Employed, but not full-time hours. */
    PART_TIME,

    /** Bounded engagement with an end date — consulting, project work. */
    CONTRACT,

    /** Self-directed work for multiple clients. */
    FREELANCE
}
