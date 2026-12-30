# 0019: Tray, start at login and notifications

- **Status:** Proposed (needs the product owner's review, above all email and the vault staying unlocked in the tray)
- **Date:** 2026-12-30
- **Phase:** 23
- **Requirements:** SRS-6, SRS-61, SRS-64, SRS-85, SRS-86

## Decisions

| Topic | Decision |
|---|---|
| Tray icon | Shown while the vault is unlocked, with "Open" and "Quit and lock the vault". It uses AWT, because JavaFX has no tray |
| Closing the window | **Ends the application and locks the vault, unless the user switches tray mode on.** In the tray the vault stays unlocked, so this is the user's choice. The first time, a notification says so. If the system has no tray, closing always ends the application |
| Start at login | An entry in the user's own `Run` key in the registry, off at first. Windows lists it under "Startup apps". The application then asks for the passphrase, once per login. Windows only |
| Before the installer exists | The entry starts Java with a file of arguments (`start.args` in the configuration folder, paths of the program only), because Windows allows 260 characters. If the project folder moves, the box must be ticked again |
| Tray notifications | For every failed run, also while the window is open. Clicking one opens the window |
| A run that keeps failing | Reported once in the tray and by email, until a run of that workflow succeeds. The notice in the window follows every failure |
| Text | The workflow and the time, never a job, the error or the candidate: a notification can show on a locked screen, and an email leaves the computer |
| Email (SRS-6 "as an option") | Off at first. From the user's address to the same address, for failed scheduled runs only. Headless runs send it too, since they have no tray |
| Email security | STARTTLS or TLS; there is no unencrypted choice. The server must prove its name before the user name, password or text is sent. The computer's name is not sent |
| Email password | In the vault's credential store only (SRS-85), never shown back. It is not used for another server or user name; those need the password typed again |
| Library | Angus Mail 2.0.5, the reference implementation of Jakarta Mail |

## Checked by hand

On Windows 11, with a temporary registry key that was removed again: the entry was made and removed, and the command in it started the application from a folder with a space and a non-ASCII letter. The real tray took the icon next to JavaFX, and the process ended afterwards. Whether the notification was **seen** on the screen is for the demo.

## Consequences

- Reminders (phase 26) use the same tray and email.
- An email that could not be sent is reported in Settings only.
- Email has been tested against a local server, not against a real provider. "Save and send a test email" does that. Providers with two-step login need an app password; those that only allow OAuth do not work.
- Windows can hide the icon behind the arrow in the taskbar, and can suppress notifications (Do not disturb).
