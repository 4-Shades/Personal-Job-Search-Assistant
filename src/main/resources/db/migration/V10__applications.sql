-- V10: applications (SRS-45 to SRS-51, SRS 2.5). What was approved and sent is kept byte for byte.
-- The revision is part of the approved hash, so an approval still matches after a restart, and
-- only the unchanged package.
CREATE TABLE application (
    id          UUID PRIMARY KEY,
    job_id      UUID NOT NULL REFERENCES job (id),
    revision    BIGINT NOT NULL CHECK (revision >= 0),
    destination VARCHAR(2000),
    prepared_at TIMESTAMP(9) WITH TIME ZONE NOT NULL,
    applied_at  TIMESTAMP(9) WITH TIME ZONE
);

CREATE TABLE application_document (
    application_id UUID NOT NULL REFERENCES application (id) ON DELETE CASCADE,
    sort_order     INTEGER NOT NULL,
    kind           VARCHAR(20) NOT NULL CHECK (kind IN ('RESUME', 'COVER_LETTER')),
    version_id     UUID NOT NULL REFERENCES document_version (id),
    content        BINARY LARGE OBJECT NOT NULL,
    PRIMARY KEY (application_id, kind)
);

CREATE TABLE application_field (
    application_id UUID NOT NULL REFERENCES application (id) ON DELETE CASCADE,
    field_name     VARCHAR(100) NOT NULL,
    field_value    VARCHAR(4000) NOT NULL,
    PRIMARY KEY (application_id, field_name)
);

-- The user's last approval of each application. It counts only while the hash still matches.
CREATE TABLE application_approval (
    application_id UUID PRIMARY KEY REFERENCES application (id) ON DELETE CASCADE,
    package_hash   CHAR(64) NOT NULL,
    approved_at    TIMESTAMP(9) WITH TIME ZONE NOT NULL
);

-- Every request to send, also a refused one. Rows are only added.
CREATE TABLE submission_attempt (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    application_id UUID NOT NULL REFERENCES application (id),
    package_hash   CHAR(64) NOT NULL,
    attempted_at   TIMESTAMP(9) WITH TIME ZONE NOT NULL,
    state          VARCHAR(20) NOT NULL
                   CHECK (state IN ('REFUSED', 'STARTED', 'SENT', 'NOT_SENT', 'UNKNOWN'))
);
CREATE INDEX submission_attempt_application ON submission_attempt (application_id);
