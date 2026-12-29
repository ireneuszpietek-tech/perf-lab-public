# EXP-AI-001 Execution Guide (Human-Run)

Step-by-step instructions to execute **EXP-AI-001** (`Context Budget vs Evidence Recall`), locate artifacts, and record your findings.

> Read [experiment.md](experiment.md) first for the research question, hypothesis, controlled variables, and measurement definitions.  
> No real API key or paid LLM call is required (`fake` mode only).

---

## Prerequisites

- JDK 21 and Git installed.
- Working directory: **repository root** (`perf-lab-public/`).
- Check that your environment can resolve the Gradle build for `domains/ai/agent-runtime` (see caveat in [verification.md](../../verification.md): Gradle `9.8.0` failed to resolve the Kotlin `2.2.20` plugin in an earlier offline environment).
- Confirm the three prepared configs are untouched:
  - `domains/ai/agent-runtime/experiments/configurations/exp-ai-001-budget-16000.json`
  - `domains/ai/agent-runtime/experiments/configurations/exp-ai-001-budget-32000.json`
  - `domains/ai/agent-runtime/experiments/configurations/exp-ai-001-budget-64000.json`

## 1. Run each experimental variant independently

Run each command from the **repository root**. Note the `Experiment artifacts: ...` path printed at the end of each run — each batch gets a random UUID directory under `domains/ai/agent-runtime/build/lab-runs/`.

### Variant A — `characterBudget = 16000`

```bash
LAB_CONFIG="$PWD/domains/ai/agent-runtime/experiments/configurations/exp-ai-001-budget-16000.json" \
  ./gradlew -p domains/ai/agent-runtime run --args='run fake KR-001 keyword'
```

### Variant B — `characterBudget = 32000`

```bash
LAB_CONFIG="$PWD/domains/ai/agent-runtime/experiments/configurations/exp-ai-001-budget-32000.json" \
  ./gradlew -p domains/ai/agent-runtime run --args='run fake KR-001 keyword'
```

### Variant C — `characterBudget = 64000`

```bash
LAB_CONFIG="$PWD/domains/ai/agent-runtime/experiments/configurations/exp-ai-001-budget-64000.json" \
  ./gradlew -p domains/ai/agent-runtime run --args='run fake KR-001 keyword'
```

*(Optional)* You can also inspect retrieval without invoking `ExperimentRunner` or writing artifacts:

```bash
LAB_CONFIG="$PWD/domains/ai/agent-runtime/experiments/configurations/exp-ai-001-budget-16000.json" \
  ./gradlew -p domains/ai/agent-runtime run --args='retrieve keyword Does shipment implement the UUIDv7 identifier strategy in ADR-0010?'
```

*(Note: `retrieve` prints the full ranking and assembled context JSON to stdout. Do not compare `retrieve` against a different question string than `KR-001` in `experiments/datasets/shipment.json`.)*

## 2. Locate the artifacts for each variant

Each batch writes to `domains/ai/agent-runtime/build/lab-runs/<batch-id>/` (ignored by Git):

| File | What it contains |
| --- | --- |
| `batch.json` | Exact config (`config.characterBudget`, `revision`, `corpus`, `linesPerChunk`), `datasetHash`, `datasetReviewStatus`, `localHarnessSourceHash`, `caseIds`, `strategies` |
| `comparison.json` / `comparison.md` | Summary entry for the single run in this batch |
| `<run-id>/manifest.json` | `runId`, `provider`, `strategy`, `caseId`, `config`, `promptVersion`, `promptTemplateHash`, `javaVersion`, `sourceManifest` (per-file SHA-256 and `redacted` flag) |
| `<run-id>/events.jsonl` | Timestamped lifecycle events (`experiment.started`, `knowledge.loaded`, `retrieval.*`, `context.assembled`, `llm.*`, `evaluation.completed`, `experiment.completed`) |
| `<run-id>/retrieval.json` | Ranked fragments with `score > 0`: `id`, `path`, `startLine`, `endLine`, `score` |
| `<run-id>/context.json` | `context.fragments` (selected), `context.rejected` (`id`, `reason`), `context.text`, `context.characterBudget`, `exactPrompt`, `promptHash` |
| `<run-id>/response.json` | `outcome`, `FakeLlmClient` response, parsed `answer` |
| `<run-id>/evaluation.json` | `structuralValid`, `errors`, `evidenceFound`, `evidenceExpected`, `retrievedEvidenceRecall`, `missingEvidence`, `humanReview` |
| `<run-id>/summary.json` | Compact metrics (`contextCharacters`, `evidenceRecall`, `retrievalMillis`, `llmMillis`, token fields `null` in fake mode) |
| `<run-id>/report.md` | Human-readable single-run summary |

To check which batch ID corresponds to which budget:

```bash
grep -H '"characterBudget"' domains/ai/agent-runtime/build/lab-runs/*/batch.json
```

## 3. Inspect original source lines for any fragment

Because `retrieval.json` does not include fragment text, inspect a fragment from the pinned revision directly with Git:

```bash
git show cf32b7c3d0ebc20a82b00b8467c204e5f9f9e32d:<path> | nl -ba | sed -n '<startLine>,<endLine>p'
```

Use the same command to verify whether each `expectedEvidence` anchor in `KR-001` exists in the corpus revision.

## 4. Record results and investigate

1. Copy your measured values and batch/run IDs into [results-template.md](results-template.md).
2. Work through the open-ended prompts in [investigation-guide.md](investigation-guide.md) using the generated traces.
3. Write your observations, hypothesis evaluation, explanations, limitations, and follow-up questions in [conclusion.md](conclusion.md).

## 5. Reproducibility notes

- Do not edit the three `exp-ai-001-budget-*.json` files between runs; create new config files if you want to test additional budgets or different `linesPerChunk`.
- Record the `localHarnessSourceHash`, `datasetHash`, and `javaVersion` from `batch.json` / `manifest.json` in `results-template.md` so future reruns can confirm equivalence.
- Note that `build/lab-runs/` is ignored by Git; raw artifacts stay local.
