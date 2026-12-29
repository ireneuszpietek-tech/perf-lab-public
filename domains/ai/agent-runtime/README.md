# Agentic Knowledge Retrieval Laboratory — Phase 1

An experimental Kotlin CLI, not a production agent service. It compares two context selection strategies over an explicitly enumerated Git snapshot and records what was supplied to the model. It does not modify the shipping domain or derive authoritative requirements.

## Start

Requires JDK 21, Git, Gradle wrapper dependencies (first build requires access to Maven/Gradle repositories). From the repository root:

```bash
./gradlew -p domains/ai/agent-runtime test
./gradlew -p domains/ai/agent-runtime run --args='retrieve keyword Does shipment implement UUIDv7?'
./gradlew -p domains/ai/agent-runtime run --args='run fake KR-001 both'
./gradlew -p domains/ai/agent-runtime run --args='run fake all both'
```

The retrieval command is independent of the model. Fake runs are offline fixture diagnostics: the fake deliberately abstains and provides no epistemic judgment or usage numbers. A normal fake run exercises both strategy paths, although an empty context never calls any model. The program returns nonzero for invalid responses, missing evidence references, empty contexts or provider failures; partial artifacts remain available. No key is required for tests or fake runs.

## Setup and methodology

- `experiments/configurations/pilot.json`: fixed source commit, reviewed-path candidate corpus, requested model, effort, context-character budget, lines per fragment and repetitions.
- `experiments/datasets/shipment.json`: eight draft cases with expected literal evidence anchors and qualitative rubrics; **must be human-reviewed** before paid execution. Verify the source revision, anchors, findings and forbidden conclusions against primary sources. Set `reviewStatus` to `approved` in a reviewed copy only. The runtime treats that field as an explicit attestation, not cryptographic authorization.
- Optional environment variables `LAB_CONFIG`, `LAB_DATASET`: absolute paths to reviewed alternatives. Keep the revision and corpus consistent with case definitions; reference case IDs are unique. Select an available model in the config (the checked-in name is inherited from the earlier prototype and has not been verified).
- `run openai` explicitly enables model calls and requires an approved dataset plus `OPENAI_API_KEY` in the environment. The default 8 x 2 x 3 pilot permits up to 48 requests, with no automatic retries; start with one case. A provider call can incur costs. Never put secrets in command arguments, configuration or questions. Review the corpus for secrets and data-sharing rights before sending it to the provider.

```bash
# With LAB_DATASET pointing to the human-approved copy, model availability checked,
# and OPENAI_API_KEY set securely in your environment:
./gradlew -p domains/ai/agent-runtime run --args='run openai KR-001 both'
```

Run it again or change `repetitions` in a separate config. Both retrieval strategies use the same fixed line chunks, prompt, source revision and character limit; strategy order alternates by case/repetition. Direct traverses the corpus in path/line order and includes whole fragments until further fragments cannot fit; this is a budget-limited baseline, not an oracle. Keyword ranks on unique token overlap (including path terms), splits camelCase, removes a small stop list, and uses stable ties; zero-match chunks are excluded. Both use the same context assembler. The budget counts UTF-16 characters including headers, not model tokens; the prompt overhead is outside the budget. This is intentionally a simple baseline, not BM25 or semantic retrieval.

## Artifacts

Under `build/lab-runs/<batch-id>/` (ignored by Git):

- `batch.json`: config, dataset digest, provider, case IDs and strategy IDs.
- `comparison.json` / `comparison.md`: per-run measures and descriptive aggregation.
- each run: `manifest.json`, `events.jsonl`, `retrieval.json`, `context.json`, `response.json`, `evaluation.json`, `summary.json`, `report.md`.

The exact prompt is saved after credential filtering; source fragments carry SHA-256 digests of the sanitized document/text, commit SHA, stable IDs and original line coordinates. Source reads use tracked regular files at an immutable revision, not the dirty working tree. A redaction flag records transformations. The curated corpus deliberately excludes credential configuration files, test JWTs and environment files. A basic redaction filter is **not a comprehensive secret scanner**; new source files require manual review. Local artifacts can contain code and engineering knowledge; do not publish them automatically.

## Interpretation

- Structural validity (schema, citations referring to actual supplied fragments, conflict indices) is not factual correctness.
- Reference evidence recall measures the fraction of predefined path + literal anchors present in selected fragments, not all relevant evidence or the actual reasoning influence. Multiple sources can support the same finding; this first dataset is narrow and includes the knowledge summaries, which may themselves make retrieval easier.
- Human semantic review remains pending. For each answer mark required findings as supported / incorrect / omitted; unsupported conclusions as present / absent; expected unknowns as recognized / not recognized. Check cited text supports claims and epistemic statuses. Review blind to the strategy when feasible. Do not equate fixture success with semantic quality.
- Report failure counts, context characters, actual provider token usage (null when absent), measured elapsed durations and variability. Compare only equivalent configuration/revision/model. Three repeats are a pilot, not statistical proof. No claims are made about the relative quality of strategies yet.

See [research protocol](../../../docs/research/agentic/HYP-AI-001-knowledge-retrieval/experiment-design.md).

Offline verification: [verification.md](../../../docs/research/agentic/HYP-AI-001-knowledge-retrieval/verification.md).
