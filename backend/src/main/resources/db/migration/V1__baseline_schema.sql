-- ===========================================================================
-- V1: baseline schema for SmartHire.
--
-- This is the complete schema, reproduced verbatim from the database that
-- existed before Flyway was adopted (5 tables, InnoDB, utf8mb4, ai_ci). It
-- runs in full ONLY against an empty database. On a database that already
-- has these tables, spring.flyway.baseline-on-migrate=true inserts a baseline
-- row at version 1 and this file is skipped, so no data is dropped.
--
-- Order matters: parents before children, because the foreign keys below are
-- resolved when the table is created.
--
-- Every status/role/work-mode column is VARCHAR(64), never a native MySQL
-- ENUM. A native ENUM must be re-declared by DDL every time a Java enum grows
-- a constant, and a missed ALTER surfaces as "Data truncated for column
-- 'status'" at write time - a 500 no unit test can see. VARCHAR(64) holds every
-- constant the enums declare today (longest: SHORTLISTED, 11 chars) with room
-- for growth.
--
-- Keeping these columns VARCHAR is a two-sided guarantee, and both sides are
-- required:
--   1. This DDL declares them VARCHAR(64).
--   2. Each entity pins @JdbcTypeCode(SqlTypes.VARCHAR), so Hibernate validates
--      the column as VARCHAR and never rewrites it back to ENUM.
-- Remove either side and Hibernate's schema tooling reverts the column to
-- ENUM on the next migration. This is why no follow-up "widening" migration is
-- needed, and why the EnumColumnGuard that used to widen them at boot was
-- deleted alongside this migration.
-- ===========================================================================

-- ---------------------------------------------------------------------------
-- users: one row per account. role is CANDIDATE or RECRUITER, stored as a
-- string so a new role needs no schema change.
-- ---------------------------------------------------------------------------
CREATE TABLE users (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    created_at DATETIME(6)  NULL,
    email      VARCHAR(255) NOT NULL,
    password   VARCHAR(255) NOT NULL,
    role       VARCHAR(64)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email)
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------------
-- recruiter_profiles: the recruiter side of the profile, one per user.
-- user_id is UNIQUE so a recruiter cannot hold two profiles.
-- ---------------------------------------------------------------------------
CREATE TABLE recruiter_profiles (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    company_name VARCHAR(255) NULL,
    created_at   DATETIME(6)  NULL,
    designation  VARCHAR(255) NULL,
    user_id      BIGINT       NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_recruiter_profiles_user UNIQUE (user_id),
    CONSTRAINT fk_recruiter_profiles_user
        FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------------
-- candidate_profiles: the candidate side. location is capped at 160 chars to
-- match the entity; salary bounds are DECIMAL(8,2) so they hold annual rupee
-- figures without floating-point drift.
-- ---------------------------------------------------------------------------
CREATE TABLE candidate_profiles (
    id                   BIGINT        NOT NULL AUTO_INCREMENT,
    created_at           DATETIME(6)   NULL,
    experience_years     INT           NULL,
    full_name            VARCHAR(255)  NULL,
    resume_link          VARCHAR(255)  NULL,
    skills               VARCHAR(255)  NULL,
    user_id              BIGINT        NULL,
    expected_salary_max  DECIMAL(8, 2) NULL,
    expected_salary_min  DECIMAL(8, 2) NULL,
    location             VARCHAR(160)  NULL,
    preferred_work_mode  VARCHAR(64)   NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_candidate_profiles_user UNIQUE (user_id),
    CONSTRAINT fk_candidate_profiles_user
        FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------------
-- jobs: a posting owned by a recruiter.
--
-- recruiter_id is NOT NULL - a job with no owner is unreachable and
-- unauthorisable, so it must be impossible to insert one.
--
-- The indexes are the exact shapes the search queries filter and sort on:
--   idx_jobs_status_created  -> the default "published, newest first" listing
--   idx_jobs_location        -> location filter
--   idx_jobs_recruiter       -> "my jobs" for a recruiter
--
-- (title, recruiter_id) is unique so the same recruiter cannot post the same
-- title twice, while allowing two recruiters to post an identical title.
-- ---------------------------------------------------------------------------
CREATE TABLE jobs (
    id                  BIGINT       NOT NULL AUTO_INCREMENT,
    created_at          DATETIME(6)  NULL,
    description         TEXT         NULL,
    experience_required INT          NULL,
    location            VARCHAR(255) NULL,
    required_skills     VARCHAR(255) NULL,
    salary_range        VARCHAR(255) NULL,
    status              VARCHAR(64)  NULL,
    title               VARCHAR(255) NOT NULL,
    recruiter_id        BIGINT       NOT NULL,
    work_mode           VARCHAR(64)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_jobs_title_recruiter UNIQUE (title, recruiter_id),
    CONSTRAINT fk_jobs_recruiter
        FOREIGN KEY (recruiter_id) REFERENCES recruiter_profiles (id)
) ENGINE = InnoDB;

CREATE INDEX idx_jobs_status_created ON jobs (status, created_at);
CREATE INDEX idx_jobs_location       ON jobs (location);
CREATE INDEX idx_jobs_recruiter      ON jobs (recruiter_id);

-- ---------------------------------------------------------------------------
-- applications: a candidate applying to a job.
--
-- (job_id, candidate_id) is unique: one application per candidate per job.
-- That is the database-level backstop that makes a duplicate apply a 409
-- instead of a 500 - the service layer catches the constraint violation and
-- translates it, but the constraint is what makes the guarantee hold even
-- under two concurrent requests.
--
-- Both FKs are NOT NULL: an application must point at a job and a candidate,
-- and making that structural is cheaper and more reliable than checking it
-- in code.
--
-- idx_applications_job_status -> a recruiter's "applicants for this job,
--                                filtered by status" screen
-- idx_applications_candidate  -> a candidate's own application list
-- ---------------------------------------------------------------------------
CREATE TABLE applications (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    applied_at   DATETIME(6) NULL,
    match_score  INT         NULL,
    status       VARCHAR(64) NULL,
    candidate_id BIGINT      NOT NULL,
    job_id       BIGINT      NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_applications_job_candidate UNIQUE (job_id, candidate_id),
    CONSTRAINT fk_applications_job
        FOREIGN KEY (job_id) REFERENCES jobs (id),
    CONSTRAINT fk_applications_candidate
        FOREIGN KEY (candidate_id) REFERENCES candidate_profiles (id)
) ENGINE = InnoDB;

CREATE INDEX idx_applications_candidate   ON applications (candidate_id);
CREATE INDEX idx_applications_job_status  ON applications (job_id, status);
CREATE INDEX idx_applications_applied_at  ON applications (applied_at);
