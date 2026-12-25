# 0003: Encrypted vault

- **Status:** Accepted
- **Date:** 2026-12-25
- **Phase:** 6
- **Requirements:** SRS-58, SRS-79, SRS-80 (V11 in part)

## Context

SRS 2.6 names an embedded H2 database encrypted with AES. H2's `CIPHER=AES` mode encrypts the file with AES-128 in XTS mode. It turns the file password into that key with `SHA256.getPBKDF2(password, salt, 10, 16)`, which is only **10 iterations** (checked in the H2 2.6.260 bytecode, `org.h2.store.fs.encrypt.FileEncrypt`). Given the passphrase directly, H2 would let anyone holding a copy of the file test passphrase guesses almost for free.

## Decision

| Topic | Decision |
|---|---|
| Libraries | H2 2.6.260 and Flyway 13.15.0 (H2 support is in `flyway-core`) |
| Key stretching | The passphrase goes through PBKDF2-HMAC-SHA256 with **600,000 iterations** (the OWASP 2023 value) and a random 16-byte salt. That costs about 0.5 s per unlock on the development machine. HMAC-SHA256 with fixed labels then derives three independent 256-bit values: the H2 file password, the H2 user password and a verifier |
| Header | `vault.properties` next to the database holds the format, KDF name, iteration count, salt and verifier. None of these is secret. A test checks that the header does not contain the passphrase |
| Wrong passphrase | Checked against the verifier before H2 is opened, so a refused attempt cannot change any file (SRS-58). The verifier gives an attacker no shortcut: each guess still costs 600,000 iterations |
| Data folder | The folder holds only `vault.mv.db`, `vault.properties` and `backups/`. The H2 trace file is turned off (`TRACE_LEVEL_FILE=0`), because it can hold SQL text, including values, in the clear |
| Migrations | Flyway runs at unlock. If anything is pending, the database is shut down and copied to `backups/vault-v<old version>-<time>.mv.db` first (SRS-80). The backup is encrypted with the same key |
| Failed migration | H2 commits DDL as it goes, so a failed migration can leave half its changes. The vault therefore copies the backup back over the database and reports where the backup is. The vault stays at the old version and keeps working |
| Test speed | Tests create vaults with 1,000 iterations. An existing vault always uses the count stored in its header |
| `*IT` classes | Surefire now includes `**/*IT.java`. Test levels are still chosen by tag |

## Consequences

- A forgotten passphrase cannot be recovered. Phase 8 must show the SRS-59 warning and offer the data export.
- The stretched keys stay in memory while the vault is open, because H2 needs them for each new connection.
- Imported files and document versions must be stored inside the database (SRS-79), in phases 13 and 19.
- An H2 upgrade that changes the file format would need an export and import. The H2 version is pinned in `pom.xml`.
- One connection stays open for the life of the vault. A connection pool, if needed, comes in phase 7.
