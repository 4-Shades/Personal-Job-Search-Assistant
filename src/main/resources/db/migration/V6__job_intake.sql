-- V6: job intake and deduplication (SRS-13, SRS-17 to SRS-19).

-- A pasted job may state only its description, so title and company may be not stated (SRS-22).
ALTER TABLE job ALTER COLUMN company DROP NOT NULL;
ALTER TABLE job ALTER COLUMN position_title DROP NOT NULL;

-- Pairs the user marked "Not a duplicate". The application writes each pair in one fixed order
-- (JobPair), so a pair is stored once.
CREATE TABLE job_not_duplicate (
    first_job  UUID NOT NULL REFERENCES job (id) ON DELETE CASCADE,
    second_job UUID NOT NULL REFERENCES job (id) ON DELETE CASCADE,
    PRIMARY KEY (first_job, second_job),
    CONSTRAINT job_pair_different CHECK (first_job <> second_job)
);

-- How jobs merged away by the user were identified, so the same listing fetched again counts as
-- a duplicate of the job it was merged into (SRS-18).
CREATE TABLE job_merged_identity (
    id             UUID PRIMARY KEY,
    kept_job       UUID NOT NULL REFERENCES job (id) ON DELETE CASCADE,
    source         VARCHAR(200) NOT NULL,
    source_job_id  VARCHAR(500),
    normalized_url VARCHAR(2000)
);

CREATE INDEX job_merged_identity_kept ON job_merged_identity (kept_job);
