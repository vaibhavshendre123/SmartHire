-- ===========================================================================
-- V3: normalise skills.
--
-- WHY
--
-- Skills used to live only inside two comma-joined VARCHAR columns:
--   jobs.required_skills      VARCHAR(255)
--   candidate_profiles.skills VARCHAR(255)
--
-- Three concrete problems with that:
--
--   1. Matching compared free text. "Java", "java" and "JAVA" were reconciled
--      by a lower()/trim() in Java at comparison time, which is a comparison
--      trick rather than a data model: nothing anywhere knew that "Spring
--      Boot" and "springboot" are the same skill, and every new synonym meant
--      another special case in code.
--   2. VARCHAR(255) is a hard ceiling. A candidate listing twelve skills
--      overflows it, so either the write fails or the value is silently
--      truncated — losing the skills after the cut, which are exactly the
--      ones the candidate thought were most important.
--   3. The database could not answer "which jobs need Kubernetes?". It was
--      one LIKE '%...%' scan away from being a full table scan over every
--      posting, because the skill list was not a value the engine could
--      index as a value.
--
-- WHAT
--
--   skills            one row per canonical skill
--   job_skills        which skills a posting requires
--   candidate_skills  which skills a candidate holds
--
-- `normalised` is the canonical comparison key (lower-cased, whitespace
-- collapsed) and carries the UNIQUE constraint, so two spellings of the same
-- skill cannot become two rows. `name` keeps the human display form so the UI
-- shows "Spring Boot", not "spring boot".
--
-- The legacy VARCHAR columns are deliberately NOT dropped here. They remain
-- the denormalised display string that existing endpoints already return, and
-- they are what the startup backfill (SkillBackfill) reads to populate the
-- new tables. Removing them is a separate, later migration once nothing reads
-- them — dropping a column that an endpoint still maps is a startup-time
-- failure, and doing both in one migration makes it hard to tell which half
-- broke.
--
-- SEEDING
--
-- Existing rows are backfilled by application code rather than by SQL. The
-- alternative — a recursive CTE splitting comma strings in MySQL — is exactly
-- the kind of clever, untestable migration that cannot be run in CI without a
-- real database and is very hard to debug when it half-applies. A backfill
-- runs in Java, is covered by unit tests, and is idempotent: it can be run
-- again after a restore without corrupting anything.
-- ===========================================================================

-- ---------------------------------------------------------------------------
-- skills: the vocabulary.
--
-- name is the display form; normalised is the comparison key. Storing both
-- means the UI does not have to re-derive a presentable label from the key,
-- and the key never has to be reconstructed from display text.
-- ---------------------------------------------------------------------------
CREATE TABLE skills (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    created_at  DATETIME(6)  NULL,
    name        VARCHAR(120) NOT NULL,
    normalised  VARCHAR(120) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_skills_normalised UNIQUE (normalised)
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------------
-- job_skills: many-to-many between a posting and the skills it asks for.
--
-- PK (job_id, skill_id) is what guarantees a posting cannot list the same
-- skill twice — the failure mode of splitting a comma string by accident.
--
-- skill_id is indexed separately because the interesting query runs the
-- other way round: "jobs requiring skill X" filters on skill_id alone.
--
-- ON DELETE CASCADE on the owning side: when a job or profile is removed,
-- its link rows are meaningless without it. Leaving them behind would leave
-- an orphaned join that nothing can ever clean up.
-- ---------------------------------------------------------------------------
CREATE TABLE job_skills (
    job_id    BIGINT NOT NULL,
    skill_id  BIGINT NOT NULL,
    PRIMARY KEY (job_id, skill_id),
    CONSTRAINT fk_job_skills_job
        FOREIGN KEY (job_id) REFERENCES jobs (id) ON DELETE CASCADE,
    CONSTRAINT fk_job_skills_skill
        FOREIGN KEY (skill_id) REFERENCES skills (id)
) ENGINE = InnoDB;

CREATE INDEX idx_job_skills_skill ON job_skills (skill_id);

-- ---------------------------------------------------------------------------
-- candidate_skills: same shape for a candidate's own skills.
-- ---------------------------------------------------------------------------
CREATE TABLE candidate_skills (
    candidate_id BIGINT NOT NULL,
    skill_id     BIGINT NOT NULL,
    PRIMARY KEY (candidate_id, skill_id),
    CONSTRAINT fk_candidate_skills_candidate
        FOREIGN KEY (candidate_id) REFERENCES candidate_profiles (id) ON DELETE CASCADE,
    CONSTRAINT fk_candidate_skills_skill
        FOREIGN KEY (skill_id) REFERENCES skills (id)
) ENGINE = InnoDB;

CREATE INDEX idx_candidate_skills_skill ON candidate_skills (skill_id);
