-- V1: the first schema (SRS 2.5): candidate profile, evidence item, job and job requirement.
-- Later entities (match result, document, application, reminder, workflow run) come with
-- the phases that use them. A NULL date or number means "not stated" (SRS-22); enumerated
-- values use an explicit NOT_STATED.

-- Candidate profile: contact details and targets. A single row.
CREATE TABLE candidate_contact (
    id          INTEGER PRIMARY KEY CHECK (id = 1),
    full_name   VARCHAR(200),
    email       VARCHAR(320),
    phone       VARCHAR(50),
    location    VARCHAR(200)
);

CREATE TABLE target_role (
    id          UUID PRIMARY KEY,
    title       VARCHAR(200) NOT NULL UNIQUE
);

CREATE TABLE target_location (
    id          UUID PRIMARY KEY,
    location    VARCHAR(200) NOT NULL UNIQUE
);

-- Structured fields that only the user can change (SRS-12). Months are stored as the first
-- day of the month. A NULL end means ongoing.
CREATE TABLE profile_employment (
    id          UUID PRIMARY KEY,
    sort_order  INTEGER NOT NULL,
    employer    VARCHAR(200) NOT NULL,
    title       VARCHAR(200) NOT NULL,
    start_month DATE NOT NULL,
    end_month   DATE,
    CONSTRAINT employment_dates CHECK (end_month IS NULL OR end_month >= start_month)
);

CREATE TABLE profile_education (
    id            UUID PRIMARY KEY,
    sort_order    INTEGER NOT NULL,
    institution   VARCHAR(200) NOT NULL,
    qualification VARCHAR(200) NOT NULL,
    start_month   DATE NOT NULL,
    end_month     DATE,
    CONSTRAINT education_dates CHECK (end_month IS NULL OR end_month >= start_month)
);

CREATE TABLE profile_certification (
    id            UUID PRIMARY KEY,
    sort_order    INTEGER NOT NULL,
    name          VARCHAR(200) NOT NULL,
    issuer        VARCHAR(200) NOT NULL,
    issued_month  DATE NOT NULL,
    expires_month DATE,
    CONSTRAINT certification_dates CHECK (expires_month IS NULL OR expires_month >= issued_month)
);

-- Evidence items with source and status (SRS-8 to SRS-10). The checks repeat the domain rules:
-- an item entered by the user is Verified (A12), and a derived item names its file or repository.
CREATE TABLE evidence_item (
    id          UUID PRIMARY KEY,
    item_type   VARCHAR(20) NOT NULL
                CHECK (item_type IN ('EDUCATION', 'EXPERIENCE', 'PROJECT', 'SKILL', 'CERTIFICATION')),
    item_text   VARCHAR(4000) NOT NULL CHECK (CHAR_LENGTH(TRIM(item_text)) > 0),
    source_kind VARCHAR(20) NOT NULL CHECK (source_kind IN ('USER', 'DOCUMENT', 'REPOSITORY')),
    source_name VARCHAR(500),
    status      VARCHAR(20) NOT NULL CHECK (status IN ('VERIFIED', 'INFERRED')),
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT evidence_source_name CHECK ((source_kind = 'USER') = (source_name IS NULL)),
    CONSTRAINT evidence_user_is_verified CHECK (source_kind <> 'USER' OR status = 'VERIFIED')
);

-- Jobs. The unique constraints back deduplication (SRS-18) and the single writer (V12).
CREATE TABLE job (
    id               UUID PRIMARY KEY,
    source           VARCHAR(200) NOT NULL,
    source_job_id    VARCHAR(500),
    company          VARCHAR(300) NOT NULL,
    position_title   VARCHAR(300) NOT NULL,
    location         VARCHAR(300),
    url              VARCHAR(2000),
    normalized_url   VARCHAR(2000),
    description      CHARACTER LARGE OBJECT NOT NULL,
    work_arrangement VARCHAR(20) DEFAULT 'NOT_STATED' NOT NULL
                     CHECK (work_arrangement IN ('ONSITE', 'HYBRID', 'REMOTE', 'NOT_STATED')),
    minimum_years    INTEGER CHECK (minimum_years BETWEEN 0 AND 40),
    deadline         DATE,
    posted_on        DATE,
    discovered_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    analysis_state   VARCHAR(20) DEFAULT 'NOT_ANALYZED' NOT NULL
                     CHECK (analysis_state IN ('NOT_ANALYZED', 'ANALYZED', 'NEEDS_REVIEW')),
    CONSTRAINT job_source_id UNIQUE (source, source_job_id),
    CONSTRAINT job_normalized_url UNIQUE (normalized_url)
);

-- Requirements extracted from a job (SRS-21), required or preferred.
CREATE TABLE job_requirement (
    id               UUID PRIMARY KEY,
    job_id           UUID NOT NULL REFERENCES job (id) ON DELETE CASCADE,
    category         VARCHAR(20) NOT NULL CHECK (category IN ('SKILL', 'TECHNOLOGY', 'QUALIFICATION')),
    required         BOOLEAN NOT NULL,
    requirement_text VARCHAR(500) NOT NULL,
    sort_order       INTEGER NOT NULL,
    CONSTRAINT job_requirement_once UNIQUE (job_id, category, required, requirement_text)
);

CREATE INDEX job_requirement_job ON job_requirement (job_id);
