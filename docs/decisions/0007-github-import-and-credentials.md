# 0007: GitHub import and credentials

- **Status:** Proposed (needs the product owner's review)
- **Date:** 2026-12-29
- **Phase:** 11
- **Requirements:** SRS-5, SRS-83 (GitHub part), SRS-85, SRS-86 (partly), SRS-88

## Decision

| Topic | Decision |
|---|---|
| Outside requests | Every request goes through the `HttpGateway` port. `JdkHttpGateway` uses java.net.http with the system proxy settings, normal redirects, a 10 s connect timeout and a 30 s request timeout. `RecordingHttpGateway` scripts replies and records requests in tests, and is reused for job sources in phase 13 |
| Account | A GitHub user name and an optional token. Without a token, only the user's public repositories are listed and read, with GitHub's lower request limit. With a token, the listing is of the token owner's own repositories, private ones included |
| Storing the token | In the vault's `credential` table (migration V5), never in `app.properties`, logs or source (SRS-85). The token field is cleared once saved and the token is never shown back. `GitHubAccount` and `HttpCall` hide it in their text form |
| Choosing repositories | One listing request per page of 100 (up to 10 pages) shows the repositories, all unticked. Only the ticked repositories are read: metadata, languages and README, three requests each (SRS-5). Repository names are checked against GitHub's `owner/name` form before any request |
| Evidence | Per repository: one Inferred project item, "name: description. Languages: … Topics: …", using the README's first paragraph when there is no description; and one Inferred skill per language with at least 5% of the code, five at most. The source is the repository. Items already in the knowledge base are skipped, as for document import (shared `KnownEvidence`) |
| Errors | A refused token, a missing repository and no network each get a message. A reached rate limit says how long to wait and is not retried (SRS-83). One repository failing does not stop the others |
| Data sent | Requests carry the token and the ticked repository names only, never candidate data (SRS-86). Saving the account counts as the user turning GitHub on |

## Consequences

- The listing request counts as reading the account, not a repository; BDD.md section 4 checks that no request names an unticked repository.
- Organisation repositories are not listed. They can be added if needed.
- Topics are kept as GitHub writes them, for example "spring-boot".
