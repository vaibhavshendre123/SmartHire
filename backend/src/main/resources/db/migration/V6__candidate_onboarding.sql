-- ===========================================================================
-- V6: candidate onboarding - education, experience, and wizard progress.
--
-- WHY THESE ARE TABLES RATHER THAN COLUMNS ON candidate_profiles
--
-- A candidate has zero or more educations and zero or more experiences. As
-- columns that becomes education_1_degree, education_2_degree... which caps
-- the candidate at an arbitrary number, cannot be queried ("show me everyone
-- with a computer science degree"), and cannot be validated per-entry.
--
-- As JSON it avoids both, but then no query can use it either, and the
-- validation would live only in Java where a migration or a second writer
-- could disagree with it. The matching engine is the obvious future consumer
-- of this data — "candidate must have a degree" and "candidate must have
-- internship experience" are real filters — and JSON makes those full scans.
--
-- ON DELETE CASCADE
--
-- Deleting a candidate profile must take its entries with it. Without the
-- cascade, the rows survive as orphans attached to nothing, which no query
-- will ever reach and no cleanup will ever find.
--
-- ON PROGRESS COLUMNS
--
-- Two timestamps rather than a single "finished" boolean, because "the
-- candidate finished the wizard" and "the candidate explicitly chose to skip
-- it" are different facts with different consequences. A skipped profile is
-- usable but thin; the product needs to know which one it is looking at in
-- order to nudge the right people, and one boolean cannot carry that.
--
-- A null in both columns means "has never made the choice" — a user who
-- logged in from an old session, or who registered before this migration
-- shipped.
-- ===========================================================================

CREATE TABLE candidate_education (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    candidate_id   BIGINT       NOT NULL,
    degree         VARCHAR(120) NOT NULL,
    institution    VARCHAR(200) NOT NULL,
    field_of_study VARCHAR(160) NULL,
    -- Year-based rather than dates: nobody remembers the month they started
    -- a degree, and a wizard that demands one gets invented values back.
    start_year     INT          NULL,
    -- NULL means "still studying" — the usual case for a current student,
    -- and cleaner than a boolean that has to be kept in sync with it.
    end_year       INT          NULL,
    grade          VARCHAR(60)  NULL,
    created_at     DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_edu_candidate
        FOREIGN KEY (candidate_id) REFERENCES candidate_profiles (id)
        ON DELETE CASCADE,
    -- Cheaper than a CHECK for the range that actually matters in a UI, and
    -- stops a 3-digit year from ever being stored.
    CONSTRAINT ck_education_year_range
        CHECK (start_year IS NULL OR (start_year >= 1900 AND start_year <= 2200)),
    CONSTRAINT ck_education_end_after_start
        CHECK (end_year IS NULL OR start_year IS NULL OR end_year >= start_year)
) ENGINE = InnoDB;

CREATE INDEX idx_candidate_education_candidate ON candidate_education (candidate_id);

CREATE TABLE candidate_experience (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    candidate_id BIGINT        NOT NULL,
    title        VARCHAR(150)  NOT NULL,
    company      VARCHAR(200)  NOT NULL,
    -- VARCHAR(64) not ENUM - see V1 for why every status/type column here is
    -- VARCHAR: adding a value must not require DDL.
    type         VARCHAR(64)   NOT NULL,
    start_date   DATE          NULL,
    -- NULL means "still here", which is also what is_current records. Both
    -- are kept because the UI edits them independently and reconciling them
    -- silently would surprise the user.
    end_date     DATE          NULL,
    is_current   BOOLEAN       NOT NULL DEFAULT FALSE,
    description  VARCHAR(1000) NULL,
    created_at   DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_exp_candidate
        FOREIGN KEY (candidate_id) REFERENCES candidate_profiles (id)
        ON DELETE CASCADE,
    CONSTRAINT ck_experience_end_after_start
        CHECK (end_date IS NULL OR start_date IS NULL OR end_date >= start_date)
) ENGINE = InnoDB;

CREATE INDEX idx_candidate_experience_candidate ON candidate_experience (candidate_id);

-- Wizard progress. See the header comment for why this is two timestamps
-- rather than one flag.
ALTER TABLE candidate_profiles
    ADD COLUMN onboarding_completed_at DATETIME(6) NULL,
    ADD COLUMN onboarding_skipped_at   DATETIME(6) NULL;
