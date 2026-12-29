# 0006: Document import

- **Status:** Proposed (needs the product owner's review)
- **Date:** 2026-12-29
- **Phase:** 10
- **Requirements:** SRS-7, SRS-10, SRS-12, SRS-79, SRS-87, SRS-88

## Decision

| Topic | Decision |
|---|---|
| Reading | PDFBox 3.0.8 for PDF and POI for DOCX, read into memory and parsed from there. No plaintext copy goes to a temporary file. Files over 20 MB, other types, damaged or password-protected files, and files with no text (such as scans) are refused with a reason. Control and format characters are removed from the text (SRS-88) |
| Splitting | Rules only, with no LLM. Known headings set the evidence type; bullets are items; skills lines split on commas, semicolons and bars; long items split at sentence ends to fit the 4,000-character column. Text before the first heading, under Summary, Objective or References, and any line with an email address, web address or phone number, is left out (SRS-87) |
| No known heading | The import is refused with a message, and nothing is stored. An LLM fallback can be added if real resumes need it |
| Status and source | Every imported item is Inferred, with the file name as its source (SRS-10) |
| Repeated imports | An item is skipped if the knowledge base already has the same type and text, ignoring case and whatever its source. Importing the same file twice adds nothing |
| Profile suggestions | A non-bullet line with a date range under Experience or Education gives an employment or education suggestion; a certification line with a month gives a certification suggestion. They show in the Profile tab and join the profile only when the user adds them (SRS-12). They are kept in memory until the vault is locked; importing again offers them again. Fields already in the profile are not suggested |
| Stored file | The original bytes go into `imported_document` (migration V4) inside the encrypted vault (SRS-79), once per SHA-256 |
| Test files | Synthetic files are generated at test time by `ImportFixtures` instead of checked-in binaries. The resume holds the phrase "Quokka Ledger 7731" for the plaintext scan |

## Consequences

- The rules suit common one-column resumes. Two-column PDFs, tables used for layout, and resumes without headings import poorly or not at all. The real labeled resumes (open item O1) should be tried before M1 ends.
- Year-only dates ("2021 - 2025") give no suggestion, because the months are unknown. The line is still imported as evidence.
- Retrieval index updates for imported items come with the index in phase 15.
