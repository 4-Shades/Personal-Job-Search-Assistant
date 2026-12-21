# 0001: Build and test stack

- **Status:** Accepted
- **Date:** 2026-12-21
- **Phase:** 1 (project skeleton)
- **Settles:** SRS 2.6 "current LTS JDK fixed at project start", TDD.md section 13 (build tool), BDD.md A11, IMPLEMENTATION.md D3

## Decisions

| Topic | Decision | Alternatives considered |
|---|---|---|
| JDK | **JDK 25 (LTS)**, Amazon Corretto 25. Enforced by `maven-enforcer-plugin` | JDK 21 (previous LTS), JDK 17 (installed, but caps JavaFX at 21). JDK 26 and 27 are not LTS |
| Build tool | **Maven 3.9.12**, pinned with the Maven wrapper (`mvnw`, `mvnw.cmd`) | Gradle |
| BDD runner (A11) | **JUnit 5 `@Nested` tests** named after each BDD.md scenario. No Cucumber dependency | Cucumber-JVM |
| Assertions (D3) | **AssertJ** (test scope, Apache 2.0) | Plain JUnit 5 assertions |
| UI toolkit | JavaFX 25.0.1 on the class path | Modular (JPMS) build, revisit for jpackage in phase 29 |
| UI tests | TestFX 4.0.18. Headless via Monocle 21.0.2 with `-Pheadless` | |
| Base package | `jobassistant` with `ui`, `app`, `domain`, `infra` (SRS 1.3) | |

## Consequences

- Maven has no test-fixtures source set. Shared fakes and builders live in the test package `jobassistant.testfixtures` (TDD.md section 3).
- JUnit tags select test groups through Surefire. The default build excludes `llm`, `acceptance`, `slow` and `report`. Profiles: `-Pllm`, `-Pacceptance`, `-Pslow`, `-Ptraceability`, `-Pall`, `-Pheadless`.
- JavaFX on the class path prints "Unsupported JavaFX configuration: classes were loaded from 'unnamed module'". This is harmless now. It goes away if the project moves to modules for the installer.
- Monocle has no release built for JavaFX 25. Version 21.0.2 passed the smoke test on 2026-12-21. Recheck it whenever JavaFX is upgraded.
- JDK 24 and later warn when native code loads from the class path, so every run passes `--enable-native-access=ALL-UNNAMED`.
