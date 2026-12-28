# 0005: Setup, unlock and Ollama health

- **Status:** Accepted
- **Date:** 2026-12-28
- **Phase:** 8
- **Requirements:** SRS-2, SRS-3, SRS-57, SRS-58, SRS-59, V14

## Decision

| Topic | Decision |
|---|---|
| D1: export offer at passphrase creation (SRS-59) | Confirmed by the product owner. The passphrase step shows the cannot-be-recovered warning and needs an "I understand" tick before the vault is created. It also says that the data export will be in Settings and is not available yet. Full export is SRS-81 (phase 28), which must put it in Settings and remove the "not available yet" wording |
| Passphrase policy | At least 12 characters (Unicode code points), typed the same twice. No rules about character classes, following NIST SP 800-63B. Confirmed by the product owner. `PassphrasePolicy.MIN_LENGTH` |
| What lives outside the vault | Only the data folder, in `app.properties` in the per-user config folder: `%APPDATA%\PersonalJobSearchAssistant` on Windows, `~/Library/Application Support/PersonalJobSearchAssistant` on macOS, and `$XDG_CONFIG_HOME/personal-job-search-assistant` (or `~/.config/...`) elsewhere. Setup suggests `~/PersonalJobSearchAssistant` as the data folder, which the user can change. The `jobassistant.configDir` system property overrides it. The file is written to a temporary file first and then moved into place |
| What lives in the vault | The Ollama address and model, in table `app_setting` (migration V2). They are saved during setup, together with the vault, and in the main window's Ollama settings. Saving rechecks Ollama at the new address |
| Ollama health check | `GET {address}/api/tags` with `java.net.http`, no proxy, no redirects and a 3 s timeout. Model names compare exactly, and a name without a tag also matches `:latest`, as Ollama does. Not running, an HTTP error status, or a reply that is not Ollama's JSON all count as "cannot be reached", each with its own reason. A missing model gives the `ollama pull` command and lists the models that are installed |
| V14 | A failed check never blocks setup. The setup steps are shown in the wizard and, after unlock, in the banner at the top of the main window |
| Start | No data folder remembered: setup. A folder is remembered but holds no vault: setup, with a notice that names the folder. Otherwise: unlock. A wizard step whose folder already holds a vault offers to use that vault and unlock it |
| Threads | View models get a background executor and a JavaFX executor (`Wiring`). Unlock (key stretching takes about 0.5 s), vault creation and the Ollama check run in the background. Tests pass `Runnable::run` for both |

## Known limits

- JavaFX `PasswordField` holds its text as a `String`, so the passphrase stays in memory until garbage collection. The field is cleared right after use, and the `char[]` copies handed to the use cases are overwritten once used. The `String` cannot be overwritten without replacing the control.
- The main window holds only the banner, the Ollama settings and a placeholder. Its views arrive from phase 9.

## Evidence

- Use cases: `CheckOllamaTest`, `CompleteSetupTest`, `UnlockTest`, `ManageOllamaSettingsTest`, `PassphrasePolicyTest`, `OllamaEndpointTest`.
- Adapters: `OllamaHealthCheckIT` runs against a local HTTP server: ready, model missing, nothing listening, HTTP 503, and a reply that is not Ollama's. `H2VaultsIT`, `JdbcSettingsRepositoryIT`, `PropertiesAppConfigStoreIT`.
- View models: `SetupViewModelTest` (V14: setup finishes with Ollama unreachable), `UnlockViewModelTest`, `MainViewModelTest` (banner with the pull command).
- Wiring: `AppFlowTest` (TestFX, real encrypted vault in a temporary folder). It covers first run with Ollama down through to the banner, then a wrong passphrase followed by the correct one.
