# 0009: Job sources and permitted discovery

- **Status:** Proposed (needs the product owner's review)
- **Date:** 2026-12-29
- **Phase:** 13
- **Requirements:** SRS-4, SRS-14, SRS-15, SRS-16, SRS-83; V6

## Decision

| Topic | Decision |
|---|---|
| Source list | Each source has a name (unique, any case; "Manual" is kept for pasted jobs), a kind (RSS or Atom feed, or career page), an http or https address, a permitted flag and the least time between requests: 1 to 3600 seconds, 5 by default (migration V7). Marking a source permitted is the user's own reading of the site's terms, so it takes a `UserEdit`. A new source starts not permitted unless the user ticks the box |
| Permission | A source not marked permitted gets no request at all, and the run log says it was skipped (SRS-15, V6) |
| Requests | Plain GETs with the generic name `personal-job-search-assistant`, no cookies and no credentials. Discovery uses its own gateway, which does not follow redirects. Redirects are followed by hand, up to 5, and only within the source's host (http to https allowed). A redirect to another site stops the source |
| Access controls (SRS-16) | These stop the source, which is reported and not retried: a redirect to a sign-in page (by path segment such as `login` or `signin`, or a host such as `login.`); status 401 or 407; a page with a password field; known CAPTCHA and challenge markers (reCAPTCHA, hCaptcha, Cloudflare Turnstile and others); and status 403. Nothing is ever answered or worked around |
| Rate limits (SRS-83) | Each source keeps its interval between all its requests, across runs, while the application is open. Status 429, or 503 with `Retry-After`, pauses the source until the time given (seconds or an HTTP date), 60 s if none is given, at most a day. A paused source is skipped with the time it may be asked again. At most 10 pages per source per run |
| Readers | RSS and Atom with Rome; DOCTYPEs are refused. Per item: the title; the link as URL; the guid or Atom id as source identifier; the description as plain text; the company from a `company` category, else the author; the location from a `location` category. Atom `rel="next"` gives the next page. Career pages are read from schema.org `JobPosting` JSON-LD, the published, machine-readable form, not by scraping the layout. `<link rel="next">` gives the next page. HTML becomes plain text with scripts and styles dropped |
| Intake | Every listing goes through `JobIntake` (decision 0008): it is normalized, and duplicates are dropped. A failing source does not stop the others |
| Run log | Shown in the Jobs tab after "Run discovery now": a summary line, then one line per source. Storing runs and scheduling come in phase 21 |

## Consequences

- The pace and pauses are kept in memory. If the application is restarted within a site's `Retry-After`, the next manual run could ask again sooner. Phase 21 can store them with the run records.
- A 403 is treated as an access control, not an error to retry. A site that blocks the generic name stays blocked until the user removes or changes the source.
- A career page without JobPosting data gives no listings, which the run log shows as "No new jobs".
- Readers never make requests themselves (the `JobSource` port has no gateway), so permission and pacing cannot be skipped by a new reader.
