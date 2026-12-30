# 0018: Single writer and headless run

- **Status:** Rejected for now by the product owner, 2026-12-30, **except that the headless run is kept** (SRS 4.3 is answered). The rest is to be decided again; until then this text describes what the code does, not what is agreed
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

**Not agreed; do not use as guidance.** A user who wants unattended runs could keep it with Windows' own protection (DPAPI), which only the same Windows account on the same computer can read. Tried with Windows PowerShell 5.1 and a passphrase with an umlaut:

```powershell
# Once, typed by the user:
Read-Host "Unlock passphrase" -AsSecureString | Export-Clixml "$env:APPDATA\PersonalJobSearchAssistant\key.xml"

# In the scheduled script:
$OutputEncoding = New-Object System.Text.UTF8Encoding $false
$key = Import-Clixml "$env:APPDATA\PersonalJobSearchAssistant\key.xml"
[System.Net.NetworkCredential]::new('', $key).Password | & java '@app.args' jobassistant.Launcher --headless
```

`app.args` holds the class path until the installer exists (phase 29). This weakens the vault: any program running under that Windows account can then unlock it. That is why it is left to the user.

## Consequences

- Without a stored passphrase, unattended runs do not work. Tray mode (phase 23) asks once per login instead.
- The data folder now also holds `vault.lock` and, for a short time, `skipped-runs.txt`.
- File locks can be unreliable on network drives. The data folder should be on a local disk.
