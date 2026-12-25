-- Test only: makes a change, then fails, so MigrationIT can check that the vault is restored.
CREATE TABLE half_done (id INTEGER);
INSERT INTO no_such_table VALUES (1);
