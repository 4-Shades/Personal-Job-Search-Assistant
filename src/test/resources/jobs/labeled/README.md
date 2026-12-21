# Labeled job descriptions

Used by the extraction spike (IMPLEMENTATION.md phase 2) and later by `ExtractionAccuracyLlmTest` (SRS-76, V10).

**Status: synthetic stand-in.** JAVA-SRS 1.7 says the 20 hand-labeled descriptions from the web variant are reused here. They were not found on this machine, so these 20 synthetic descriptions and their labels were drafted instead. Replace them with the real set when it is available: the test reads every `jd-*.txt` that has a matching `jd-*.labels.json`, so no code change is needed.

The labels were drafted by the assistant, not by a human. Review them before trusting the recall number.

## Format

Each `jd-NN.txt` holds one job description as plain text. Each `jd-NN.labels.json` holds the expected extraction:

| Field | Meaning |
|---|---|
| `requiredSkills`, `requiredTechnologies` | What the job requires. Skills are capabilities (REST API design). Technologies are named languages, frameworks and tools (Spring Boot) |
| `preferredSkills`, `preferredTechnologies` | Nice-to-have items |
| `requiredQualifications`, `preferredQualifications` | Degrees, certifications, portfolios |
| `minimumYearsExperience` | Smallest number of years stated, or `null` if not stated |
| `workArrangement` | `ONSITE`, `HYBRID`, `REMOTE` or `NOT_STATED` |
| `deadline` | `YYYY-MM-DD`, or `null` if not stated |

A label may list accepted spellings separated by `|`, for example `"REST API design|RESTful API|REST API"`. An extracted item matches a label when, after lowercasing and removing punctuation, it equals one spelling or contains it as whole words.
