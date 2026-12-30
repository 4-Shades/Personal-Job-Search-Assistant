# Personal Job Search Assistant (Java Desktop)

Single-user desktop application that finds job vacancies, scores how well each fits, drafts evidence-backed resumes and cover letters, and tracks applications. Everything runs locally with an encrypted database and a local Ollama model.

## Documents

| File | Contents |
|---|---|
| [docs/BDD.md](docs/BDD.md) | Behavior scenarios for every JAVA-SRS requirement |
| [docs/TDD.md](docs/TDD.md) | Test levels, fakes, test lists and build order |
| [docs/IMPLEMENTATION.md](docs/IMPLEMENTATION.md) | The 32-phase implementation guide |
| [docs/decisions/](docs/decisions/) | Decision records |
| [docs/spikes/](docs/spikes/) | Spike results, such as extraction accuracy |
| [docs/log.md](docs/log.md) | Daily log |

## Requirements

- JDK 25 (for example Amazon Corretto 25), with `JAVA_HOME` pointing to it
- Maven is not needed: use the wrapper (`mvnw` / `mvnw.cmd`)
- From phase 2: Ollama with `llama3.2:3b` pulled

## Commands

| Command | Does |
|---|---|
| `mvnw test` | Default build: `unit`, `usecase`, `integration` and `ui` tests |
| `mvnw test -Pheadless` | Same, with UI tests run without a visible window |
| `mvnw test -Ptraceability` | Lists JAVA-SRS requirements with no tagged test. Writes `target/traceability-report.txt` |
| `mvnw test -Pllm` | LLM tests, including extraction accuracy. Needs Ollama. Options: `-Dollama.model=...`, `-Dollama.baseUrl=...`, `-Djobs.dir=...` (another labeled sample). Reports go to `target/extraction-accuracy/`, and the documents of the M1 journey to `target/m1-journey/` |
| `mvnw test -Pacceptance` | Acceptance tests |
| `mvnw test -Pslow` | Performance tests |
| `mvnw test -Pall` | Every test group |
| `mvnw javafx:run` | Start the application |

On Windows use `mvnw.cmd`.

## Test conventions

- Tag every test with its level (`unit`, `usecase`, `integration`, `ui`, `llm`, `acceptance`, `slow`) and with the requirements it serves (`@Tag("SRS-28")`).
- Shared fakes and builders go in `jobassistant.testfixtures`.
- See [docs/TDD.md](docs/TDD.md) section 4.
