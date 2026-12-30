-- V9: workflow runs (SRS-64, SRS 2.5). job_id has no foreign key: a run stays in the log when its
-- job is deleted or merged. The message is the result, or the error of a failed run.
CREATE TABLE workflow_run (
    id           UUID PRIMARY KEY,
    workflow     VARCHAR(20) NOT NULL CHECK (workflow IN ('DISCOVERY', 'ANALYSIS', 'DOCUMENTS')),
    started_by   VARCHAR(20) NOT NULL CHECK (started_by IN ('USER', 'SCHEDULE', 'RETRY')),
    job_id       UUID,
    state        VARCHAR(20) NOT NULL CHECK (state IN ('RUNNING', 'SUCCEEDED', 'FAILED')),
    started_at   TIMESTAMP(9) WITH TIME ZONE NOT NULL,
    ended_at     TIMESTAMP(9) WITH TIME ZONE,
    message      VARCHAR(2000) NOT NULL,
    CHECK ((state = 'RUNNING') = (ended_at IS NULL))
);
CREATE INDEX workflow_run_started ON workflow_run (started_at);
