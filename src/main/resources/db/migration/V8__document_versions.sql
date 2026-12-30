-- V8: generated documents, one row per saved version (SRS-44). Rows are only added. The job is
-- referenced without a cascade, so a job that has documents cannot be deleted by accident.
CREATE TABLE document_version (
    id             UUID PRIMARY KEY,
    job_id         UUID NOT NULL REFERENCES job (id),
    kind           VARCHAR(20) NOT NULL CHECK (kind IN ('RESUME', 'COVER_LETTER')),
    version_number INTEGER NOT NULL CHECK (version_number >= 1),
    opening        VARCHAR(2000) NOT NULL,
    closing        VARCHAR(2000) NOT NULL,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT document_version_once UNIQUE (job_id, kind, version_number)
);

-- Employers, education and certifications as they were copied from the profile (SRS-37).
CREATE TABLE document_field (
    version_id  UUID NOT NULL REFERENCES document_version (id) ON DELETE CASCADE,
    sort_order  INTEGER NOT NULL,
    field_kind  VARCHAR(20) NOT NULL CHECK (field_kind IN ('EMPLOYMENT', 'EDUCATION', 'CERTIFICATION')),
    first_text  VARCHAR(200) NOT NULL,
    second_text VARCHAR(200) NOT NULL,
    start_month DATE NOT NULL,
    end_month   DATE,
    PRIMARY KEY (version_id, sort_order)
);

-- A claim keeps its id across versions, so an edit can be followed.
CREATE TABLE document_claim (
    version_id UUID NOT NULL REFERENCES document_version (id) ON DELETE CASCADE,
    claim_id   UUID NOT NULL,
    sort_order INTEGER NOT NULL,
    section    VARCHAR(20) NOT NULL CHECK (section IN ('EXPERIENCE', 'PROJECTS', 'SKILLS', 'LETTER')),
    claim_text VARCHAR(2000) NOT NULL,
    PRIMARY KEY (version_id, claim_id)
);

-- No reference to evidence_item: evidence can be deleted, and the version still records its link.
CREATE TABLE document_claim_evidence (
    version_id  UUID NOT NULL,
    claim_id    UUID NOT NULL,
    evidence_id UUID NOT NULL,
    PRIMARY KEY (version_id, claim_id, evidence_id),
    FOREIGN KEY (version_id, claim_id) REFERENCES document_claim (version_id, claim_id) ON DELETE CASCADE
);
