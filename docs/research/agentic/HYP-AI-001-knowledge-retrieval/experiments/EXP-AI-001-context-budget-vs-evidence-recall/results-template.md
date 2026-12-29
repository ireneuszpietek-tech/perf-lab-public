# EXP-AI-001 — Results Template

> **Status:** empty template — **populate only after executing the three variants yourself**.  
> See [README.md](README.md) for commands and [experiment.md](experiment.md) for exact metric definitions.

## Environment & Provenance

| Field | Value |
| --- | --- |
| Execution date (UTC) | |
| Operator | |
| Host OS / CPU / RAM | |
| JDK version (`javaVersion` in `manifest.json`) | |
| Build method (e.g., `./gradlew` vs manual compile) | |
| Git HEAD commit | |
| `revision` (corpus commit in `batch.json`) | `cf32b7c3d0ebc20a82b00b8467c204e5f9f9e32d` |
| `datasetHash` (from `batch.json`) | |
| `datasetReviewStatus` (from `batch.json`) | |
| `localHarnessSourceHash` (from `batch.json`) | |
| Provider / mode | `fake` |
| Case ID | `KR-001` |
| Strategy | `keyword-v1` |
| `linesPerChunk` | `24` |

## Variant Measurements

| Metric | Variant A (`16000`) | Variant B (`32000`) | Variant C (`64000`) |
| --- | --- | --- | --- |
| Batch ID (`build/lab-runs/<batch-id>`) | | | |
| Run ID (`<run-id>`) | | | |
| Outcome (`summary.json` -> `outcome`) | | | |
| `structuralValid` (`evaluation.json`) | | | |
| `evidenceExpected` | | | |
| Corpus availability check (count present in pinned snapshot) | | | |
| Ranked fragment count (`retrieval.json` length) | | | |
| Ranked fragments containing expected anchors (manual check) | | | |
| Selected fragment count (`context.fragments` length) | | | |
| Rejected — `"budget"` count (`context.rejected`) | | | |
| Rejected — `"duplicate"` count (`context.rejected`) | | | |
| `evidenceFound` (in assembled context) | | | |
| `retrievedEvidenceRecall` (`evidenceFound / evidenceExpected`) | | | |
| `missingEvidence` (list `path` + `contains`) | | | |
| Actual context size (`contextCharacters`, UTF-16 chars) | | | |
| Budget utilization (`contextCharacters / characterBudget`) | | | |
| Prompt total length (`exactPrompt.length`, UTF-16 chars) | | | |
| `retrievalMillis` | | | |
| `llmMillis` (`FakeLlmClient`) | | | |
| `inputTokens` / `outputTokens` (expect `null` in fake mode) | | | |

## Per-Anchor Trace Table (`KR-001`)

| Anchor (`path` + `contains`) | Available in corpus? | In `retrieval.json` (rank / score)? | Variant A (`16000`): included / rejected reason? | Variant B (`32000`): included / rejected reason? | Variant C (`64000`): included / rejected reason? |
| --- | --- | --- | --- | --- | --- |
| `docs/architecture/adr/ADR-0010_Public_Private_Identifier_Pattern.md` — `"UUIDv7 (or time-based UUID)"` | | | | | |
| `domains/shipping/shipment/libs/application/src/main/kotlin/ip/logistics/shipping/parcel/application/command/CreateShipmentHandler.kt` — `"UUID.randomUUID()"` | | | | | |

## Notes / Anomalies Observed

*(Leave blank until execution. Record any unexpected errors, redacted files, or deviations from documented commands.)*
