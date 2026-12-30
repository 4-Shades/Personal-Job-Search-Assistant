# 0018: Single writer and headless run

- **Status:** Revised as the product owner asked, 2026-12-30: the headless run is kept, and the recipe for saving the passphrase is removed
- **Date:** 2026-12-30
- **Phase:** 22
- **Requirements:** SRS-62, SRS-63, SRS-65; V12; assumption A9; SRS 4.3 (is the headless run needed?)

## Decisions

| Topic | Decision |
|---|---|
| Is the headless run needed besides tray mode? | **Yes, kept.** SRS-62 requires it, and it serves those who do not want the application in the tray all day. It shares all its work with the window, so it costs little |
| Single writer (A9) | Whoever opens the vault holds an exclusive lock on `vault.lock` in the data folder, taken before anything is read. This covers a second window too. The operating system gives the lock back when the process ends, even after a crash. The empty file stays |
| Starting it | `--headless`. Runs what is due, by the same schedules as the window, then ends. No JavaFX is loaded |
| The vault is open | The headless run ends with code 0 and leaves a notice. The open application does the due work itself, so nothing is lost |
| The window opened during a headless run | The unlock screen says that the vault is in use, and to wait or close the other window |
| The notice | A line with the time and the reason in `skipped-runs.txt` in the data folder, outside the vault, because the vault is locked. It holds nothing personal. The interface reads it at unlock and every 30 seconds, and deletes it |
| Telling the user | Each reason is announced once above the tabs while the application is open; the Automation tab counts the rest. A task every few minutes would otherwise announce itself all day |
| Runs that failed without a window | Reported when the vault is next unlocked, as long as the last scheduled run of that workflow failed |
| Exit codes | 0: done, nothing due, or skipped because the application was open. 1: a run failed. 2: the vault could not be opened |
| Output | Names the workflow and whether it failed, never a job or the candidate (SRS-87) |

## The passphrase

SRS-58 requires the passphrase at every start, and a scheduled run has nobody to type it. The headless run asks for it in a terminal, or reads the first line of the standard input (UTF-8). It does not accept it on the command line, where other programs can read it. **The application does not store it.**

How a user could keep the passphrase for unattended runs is deliberately left out: the product owner rejected a recipe for it on 2026-12-30.

## Consequences

- A headless run needs someone, or something the user set up, to give the passphrase. The application offers no way to store it. Tray mode (phase 23) asks once per login instead.
- The data folder now also holds `vault.lock` and, for a short time, `skipped-runs.txt`.
- File locks can be unreliable on network drives. The data folder should be on a local disk.
