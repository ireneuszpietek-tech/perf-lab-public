# Phase 1 offline verification — 2026-12-28

Source fixture revision: `cf32b7c3d0ebc20a82b00b8467c204e5f9f9e32d`.
Status: **offline source compilation and fixture execution verified; Gradle dependency resolution and real-provider execution not verified.**

## Procedure and results

- The checked-in Gradle 9.8.0 wrapper failed to download its distribution due to network access from Java. The distribution was subsequently downloaded via HTTPS using the environment's trusted proxy certificate.
- Local Gradle 9.8.0 could not resolve the already-declared Kotlin 2.2.20 Gradle plugin in this environment, including before implementation. This is a build verification gap; no claim that `./gradlew test` passed.
- Fallback: downloaded the declared Kotlin 2.2.20 compiler/stdlib/test libraries, Jackson 2.20.0 (annotations 2.20), JUnit 4.13.2 and required compiler/runtime dependencies from Maven Central using HTTPS; compiled all main and test Kotlin sources with `K2JVMCompiler -no-stdlib -no-reflect -jvm-target 21` under OpenJDK 21.0.13.1. Executed tests with `org.junit.runner.JUnitCore ip.logistics.ai.agent.LaboratoryTest`: **12 passed**.
- Executed independent keyword retrieval for the UUIDv7 question against the actual pinned Git corpus; exit 0.
- Executed full `run fake all both` matrix (8 cases x 2 strategies x 3 repetitions) using the compiled classes; exit 0. Verified all 48 run summaries and trace files, null model token usage, and absence of the checked known dev credential in the generated artifacts.
- No paid or real-model calls. No shipping domain changes or full-repository build.

## Draft retrieval diagnostics

The draft anchors were statically checked against the pinned source revision. They have not been independently approved. The following values measure only selection of these draft anchors and context length; the fake model intentionally abstains.

| Strategy | Runs | Structural valid | Mean draft-anchor recall | Mean context chars |
|---|---:|---:|---:|---:|
| direct-v1 | 24 | 24 | 18.75% | 15973 |
| keyword-v1 | 24 | 24 | 50.00% | 15859.875 |

The direct baseline is budget-limited and sorted by path. Three repeats of deterministic retrieval are not independent statistical observations. Both strategies missed all reference anchors for KR-003 and KR-006 under these settings. Selection quality is not answer quality; these are fixture diagnostics, not validation of HYP-AI-001. The near-equal budget usage is not evidence that keyword reduces token cost.

Raw traces are local build outputs, not committed. Reproduce using the documented commands. The next human gate is review of the dataset and corpus; then validate the Gradle build and provider compatibility before interpreting real-model results.
