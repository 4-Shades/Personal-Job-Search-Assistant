-- V7: the job source list (SRS-14). A source is fetched only when permitted is TRUE (SRS-15),
-- and no faster than one request per min_interval_seconds (SRS-83).
CREATE TABLE job_source (
    id                   UUID PRIMARY KEY,
    name                 VARCHAR(200) NOT NULL,
    name_key             VARCHAR(200) NOT NULL UNIQUE,
    kind                 VARCHAR(20) NOT NULL CHECK (kind IN ('RSS', 'CAREER_PAGE')),
    url                  VARCHAR(2000) NOT NULL,
    permitted            BOOLEAN DEFAULT FALSE NOT NULL,
    min_interval_seconds INTEGER NOT NULL CHECK (min_interval_seconds BETWEEN 1 AND 3600),
    sort_order           INTEGER NOT NULL
);
