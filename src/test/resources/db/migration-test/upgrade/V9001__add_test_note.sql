-- Test only: stands in for a future migration, so MigrationIT can upgrade an older vault.
ALTER TABLE evidence_item ADD COLUMN test_note VARCHAR(50);
