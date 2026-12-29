-- V5: API keys and tokens (SRS-85), only ever in the encrypted vault.
CREATE TABLE credential (
    name       VARCHAR(100) PRIMARY KEY,
    secret     VARCHAR(4000) NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
