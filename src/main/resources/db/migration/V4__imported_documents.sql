-- V4: imported files, kept inside the encrypted vault (SRS-79). The same bytes are stored once.
CREATE TABLE imported_document (
    id          UUID PRIMARY KEY,
    file_name   VARCHAR(500) NOT NULL,
    media_type  VARCHAR(200) NOT NULL,
    sha256      CHAR(64) NOT NULL UNIQUE,
    size_bytes  BIGINT NOT NULL CHECK (size_bytes >= 0),
    content     BINARY LARGE OBJECT NOT NULL,
    imported_at TIMESTAMP WITH TIME ZONE NOT NULL
);
