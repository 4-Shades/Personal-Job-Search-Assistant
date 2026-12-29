-- V3: job targets (SRS-30). Roles and locations keep the order the user gave; the target work
-- arrangements get their own table. NOT_STATED describes a job, so it cannot be a target.
ALTER TABLE target_role ADD COLUMN sort_order INTEGER DEFAULT 0 NOT NULL;
ALTER TABLE target_location ADD COLUMN sort_order INTEGER DEFAULT 0 NOT NULL;

CREATE TABLE target_work_arrangement (
    arrangement VARCHAR(20) PRIMARY KEY CHECK (arrangement IN ('ONSITE', 'HYBRID', 'REMOTE'))
);
