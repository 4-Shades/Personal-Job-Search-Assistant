-- V2: settings kept in the vault, such as the Ollama address and model (SRS-2).
CREATE TABLE app_setting (
    setting_key   VARCHAR(100) PRIMARY KEY,
    setting_value VARCHAR(2000) NOT NULL
);
