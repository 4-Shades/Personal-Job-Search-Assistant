# 0020: Application packages and manual submission

- **Status:** Proposed, awaiting the product owner
- **Date:** 2026-12-30
- **Phase:** 24
- **Requirements:** SRS-1, SRS-45 to SRS-48, SRS-50, SRS-51

## Decisions

| Topic | Decision |
|---|---|
| What a package holds | The newest resume and cover letter as DOCX, byte for byte; the name, email, phone and location from the profile; and the job's page. The user can add, change and remove values, and put in another saved version |
| No cover letter | Allowed, because generation can end without one. The application says so. Without a resume nothing can be prepared |
| One open application per job | "Prepare application" shows the job's unsent application again instead of making a second one. After it is sent, another can be prepared |
| Status | Worked out from the approval and the time sent: Preparing, Ready (approved as it is now) or Applied. A stored status could disagree with the approval |
| Approval across restarts | Stored in the vault with the package's hash and revision, so it still counts after a restart, and only for the unchanged package |
| Claims at approval | Checked again against the evidence of that moment (SRS-39). Preparing and approving can be days apart |
| Applying twice (SRS-51) | The warning names the position and the date. It also appears for a second application for the same job if the job states no company or title. "Cancel" has the focus, so pressing "Approve" twice approves nothing |
| A typed value that is not set | Stops the approval with an explanation. Otherwise the user could believe they had approved it |
| Manual submission | "Open application page" and "Mark as applied" need an approved application. A request without approval is recorded as refused. Opening a page sends nothing and is not recorded |
| What the browser gets | The job's address only, without candidate data (SRS-86). Only `http` and `https` addresses are opened, because a listing could name an address that starts a program |
| Files to upload | "Save resume..." and "Save letter..." write the bytes in the package. Exporting again could give other contact details than those approved |
| After "Mark as applied" | The documents and values no longer change. The application is not sent again, by hand or through a channel |
| Who can approve | As in decision 0013. `ArchitectureTest` now also checks that only the approval gate stores approvals, and that only the interface uses `app.application`, so workflows, the scheduler and the headless run cannot reach it |
| Merged duplicate jobs | Their applications move to the kept job. An unsent one needs approval again, because the job is part of what was approved |

## Consequences

- "Mark as applied" cannot be undone yet. Phase 25 adds the other statuses and the dated history, which will allow corrections (A8).
- Unsent applications cannot be deleted. They stay in the list as Preparing or Ready.
- If the contact details change after preparing, the package keeps the old ones, in its values and in its documents. The user has to change the values and put the documents in the package again, which renews their contact details.
- `SubmitApplication` has no channel yet. Sending through portals is SRS-49, in SRS phase 3. An unknown outcome can only arise there, so settling it as "not sent" waits for that phase. "Mark as applied" already settles it as sent.
- Opening a page was tested up to the call to the operating system. Windows reports that it supports the call. Seeing the browser open is for the demo.
