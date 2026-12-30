# 0015: Document review and DOCX export

- **Status:** Proposed (needs the product owner's review)
- **Date:** 2026-12-30
- **Phase:** 19
- **Requirements:** SRS-37, SRS-39, SRS-40, SRS-41, SRS-42, SRS-44; V1

## Review

- The Documents tab shows the document as a table: each line, the evidence it is linked to, and the result of the check. Lines copied from the profile say so.
- The user can change a claim's text, remove it, link other Verified evidence to it, or unlink evidence. After each change only the changed claim is checked again (SRS-41).
- Linking evidence is not enough to clear a flag. The text is still compared with the linked evidence (decision 0013).
- Employers, titles, dates, education and certifications cannot be edited in the document. They change in the Profile tab, and "Use current profile" copies them into the document again.

## Edits and versions

- Edits are kept in memory until "Save as new version". A saved version never changes (SRS-44).
- Edits left unsaved when the vault is locked or the window is closed are saved as new versions. A crash loses them.
- A document with flagged claims can be saved, but not exported.

## Export

- The Export button is disabled while a claim is flagged, a copied profile field is no longer in the profile, or a change is not saved. The export use case makes the same check against the vault at that moment, so the button is not the only guard.
- Only saved versions are exported, so the file always matches a version in the vault.
- The file is written beside the target first and then moved into place. A failed export leaves an existing file as it was.
- The layout is plain on purpose: one column, headings, bullets, no tables, text boxes or images. The aim is that applicant tracking systems can read it; this was not tested with one.
- **The exported file is not encrypted.** It is outside the vault, at the place the user chose.

## Contact details

- Full name, email, phone and location are entered in the Profile tab and kept in the vault, in the table that exists since migration V1. No migration was needed.
- They are read when a document is shown or exported, and are not part of a version. A corrected phone number therefore applies to every version. The price is that an old version exported again carries today's contact details.
- They are not given to the language model.
- A missing name is pointed out but does not block the export.

## Open

- PDF export is a later phase.
- Experience bullets still follow the list of employers instead of standing under one (decision 0014).
