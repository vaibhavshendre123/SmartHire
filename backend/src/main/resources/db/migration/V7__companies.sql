-- ===========================================================================
-- V7: companies.
--
-- WHY A TABLE RATHER THAN MORE COLUMNS ON recruiter_profiles
--
-- recruiter_profiles currently holds companyName and designation. That makes
-- the company an attribute of one recruiter's account, which is the shape
-- that lets anybody claim any company: there is nothing to attach a
-- verification to, so "verified" would have to mean "this person typed a name
-- and we believe them".
--
-- A company is an organization that outlives any single employee's account.
-- Making it a first row means:
--
--   * verification belongs to the company, not to the recruiter who happened
--     to set it up — so a second recruiter from the same verified company
--     does not start from zero, and a fake one cannot get a fresh profile per
--     recruiter;
--   * several recruiters can belong to one company, which is what actually
--     happens in an agency or a multi-recruiter in-house team;
--   * the structured fields below are queryable — "show me all openings from
--     companies with 50+ employees" becomes a join, not a scan of strings.
--
-- MIGRATION NOTE
--
-- Existing recruiters keep working: recruiter_profiles.company_id starts
-- NULL, and the old companyName column stays as the display fallback. A
-- recruiter with no company row is exactly an unverified company of one —
-- which is what the verification ladder treats them as. Nothing is rewritten
-- here because nothing can be: the old rows contain only a free-text name,
-- and there is nothing honest to migrate it into.
-- ===========================================================================

CREATE TABLE companies (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,

    -- Legal entity name, as it appears on the registration certificate.
    legal_name            VARCHAR(200) NOT NULL,
    -- What candidates see. Often the same, often not ("Alphabet Inc." vs
    -- "Google").
    display_name          VARCHAR(200) NOT NULL,

    website               VARCHAR(300) NULL,
    industry              VARCHAR(120) NULL,

    -- VARCHAR not ENUM, as everywhere else in this schema (see V1).
    -- SOLO | SMALL | MEDIUM | LARGE | ENTERPRISE — bands, not headcounts,
    -- because candidates filter on band and nobody knows their exact
    -- number to the digit.
    employee_count_band   VARCHAR(32)  NULL,
    founded_year          INT          NULL,
    about                 VARCHAR(2000) NULL,

    -- Registration identifier: CIN in India, company number in the UK, EIN
    -- elsewhere. Free text on purpose — the format differs per country, and
    -- validating an unknown country's identifier badly is worse than not
    -- validating it at all. It is cross-checked by a human during review,
    -- which is the check that actually carries weight.
    registration_number   VARCHAR(64)  NULL,

    -- The email the company can be reached at, and the one domain
    -- verification proves control of. Stored separately from the recruiter's
    -- own account email: an employee proving their own mailbox is not the
    -- same claim as proving the company's.
    verification_email    VARCHAR(255) NULL,

    -- One certificate is enough for this phase; a documents table is the
    -- step after there is a reason to want several.
    cert_stored_name      VARCHAR(120) NULL,
    cert_original_name    VARCHAR(255) NULL,
    cert_content_type     VARCHAR(100) NULL,
    cert_size_bytes       BIGINT       NULL,
    cert_uploaded_at      DATETIME(6)  NULL,

    -- UNVERIFIED | DOMAIN_VERIFIED | VERIFIED | REJECTED
    -- See CompanyVerificationStatus for what each one is worth.
    verification_status   VARCHAR(32)  NOT NULL DEFAULT 'UNVERIFIED',
    -- Why a company was rejected. Kept rather than dropped, because "fix it
    -- and apply again" needs something to fix, and a rejected company that
    -- simply vanishes is a support ticket.
    rejection_reason      VARCHAR(500) NULL,
    verified_at           DATETIME(6)  NULL,

    created_at            DATETIME(6)  NOT NULL,
    updated_at            DATETIME(6)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT ck_company_founded_year
        CHECK (founded_year IS NULL OR (founded_year >= 1800 AND founded_year <= 2200))
) ENGINE = InnoDB;

-- Branches. A company has one or many; the HQ is simply the row marked
-- is_headquarters, which keeps "where are you based" answerable without
-- special-casing a second table.
CREATE TABLE company_locations (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    company_id      BIGINT       NOT NULL,
    city            VARCHAR(160) NOT NULL,
    state           VARCHAR(160) NULL,
    country         VARCHAR(120) NOT NULL,
    is_headquarters BOOLEAN      NOT NULL DEFAULT FALSE,
    PRIMARY KEY (id),
    CONSTRAINT fk_location_company
        FOREIGN KEY (company_id) REFERENCES companies (id)
        ON DELETE CASCADE
) ENGINE = InnoDB;

CREATE INDEX idx_company_locations_company ON company_locations (company_id);

-- What the company does, as short tags. Normalised enough to filter on later
-- without pretending to be a controlled vocabulary — a recruiting site that
-- demands "choose from this list of industries" loses most of its data on
-- day one.
CREATE TABLE company_services (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    company_id BIGINT       NOT NULL,
    name       VARCHAR(100) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_service_company
        FOREIGN KEY (company_id) REFERENCES companies (id)
        ON DELETE CASCADE
) ENGINE = InnoDB;

CREATE INDEX idx_company_services_company ON company_services (company_id);

-- Link a recruiter to their company. Nullable: an unlinked recruiter is an
-- unverified company of one, which the verification ladder handles.
ALTER TABLE recruiter_profiles
    ADD COLUMN company_id BIGINT NULL,
    ADD CONSTRAINT fk_recruiter_company
        FOREIGN KEY (company_id) REFERENCES companies (id)
        ON DELETE SET NULL;

CREATE INDEX idx_recruiter_profiles_company ON recruiter_profiles (company_id);
