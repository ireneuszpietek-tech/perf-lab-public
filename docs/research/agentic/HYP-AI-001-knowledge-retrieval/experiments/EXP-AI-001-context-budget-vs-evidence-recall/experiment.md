# EXP-AI-001 — Context Budget vs Evidence Recall

**Status:** prepared for human execution; **not executed**, no results recorded.  
**Related hypothesis:** [HYP-AI-001](../../hypothesis.md) (narrower follow-up experiment holding the retrieval strategy constant).  
**Related runtime docs:** [agent-runtime/README.md](../../../../../../domains/ai/agent-runtime/README.md), [experiment-design.md](../../experiment-design.md), [verification.md](../../verification.md).

---

## 1. Research Question

> How does the context budget affect the coverage of relevant engineering evidence supplied to an LLM?

## 2. Hypothesis and Competing Explanation

- **Hypothesis:** Increasing `characterBudget` (`16000` → `32000` → `64000` UTF-16 characters) may improve reference evidence recall without changing the retrieval strategy (`keyword-v1`).
- **Competing explanation:** Missing evidence may result from retrieval ranking, tokenization, chunking, or corpus composition rather than the context budget itself.

> This experiment isolates **evidence selection and context assembly** using `FakeLlmClient`. It does **not** measure LLM reasoning, semantic correctness, or real-model answer quality.

## 3. Experimental Design

### Independent Variable

| Variant | Configuration file | `characterBudget` (UTF-16 chars) |
| --- | --- | ---: |
| A | [exp-ai-001-budget-16000.json](../../../../../../domains/ai/agent-runtime/experiments/configurations/exp-ai-001-budget-16000.json) | `16000` |
| B | [exp-ai-001-budget-32000.json](../../../../../../domains/ai/agent-runtime/experiments/configurations/exp-ai-001-budget-32000.json) | `32000` |
| C | [exp-ai-001-budget-64000.json](../../../../../../domains/ai/agent-runtime/experiments/configurations/exp-ai-001-budget-64000.json) | `64000` |

### Controlled Variables (Verified Identical Across Variants)

| Variable | Fixed value | Source / implementation |
| --- | --- | --- |
| Repository source revision | `cf32b7c3d0ebc20a82b00b8467c204e5f9f9e32d` | `revision` in all 3 configs and `shipment.json`; loaded via `GitKnowledgeSource.load(...)` |
| Knowledge corpus | 18 tracked files (same list as `pilot.json`) | `corpus` array in all 3 configs |
| Evaluation dataset & case | `KR-001` (`"Does shipment implement the UUIDv7 identifier strategy in ADR-0010?"`) | [shipment.json](../../../../../../domains/ai/agent-runtime/experiments/datasets/shipment.json) |
| Retrieval strategy | `keyword` (`keyword-v1`) | `KeywordRetriever` in [Retrieval.kt](../../../../../../domains/ai/agent-runtime/src/main/kotlin/ip/logistics/ai/agent/retrieval/Retrieval.kt) |
| Chunking configuration | `linesPerChunk = 24` | `KnowledgeSnapshot.fragments(...)` in [Knowledge.kt](../../../../../../domains/ai/agent-runtime/src/main/kotlin/ip/logistics/ai/agent/knowledge/Knowledge.kt) |
| Context assembly | `ContextAssembler.assemble(...)` | [Context.kt](../../../../../../domains/ai/agent-runtime/src/main/kotlin/ip/logistics/ai/agent/context/Context.kt) |
| Evaluation criteria | `AnswerEvaluator.evaluate(...)` | [Evaluation.kt](../../../../../../domains/ai/agent-runtime/src/main/kotlin/ip/logistics/ai/agent/evaluation/Evaluation.kt) |
| LLM client | `FakeLlmClient` (offline fixture; no API calls) | [Llm.kt](../../../../../../domains/ai/agent-runtime/src/main/kotlin/ip/logistics/ai/agent/llm/Llm.kt) |
| Repetitions | `1` per variant (see note below) | `repetitions` in all 3 configs |
| Model / effort / timeout | `gpt-6-luna` / `low` / `60` (unused by `FakeLlmClient`, retained for parity with `pilot.json`) | `ExperimentConfig` in [Experiment.kt](../../../../../../domains/ai/agent-runtime/src/main/kotlin/ip/logistics/ai/agent/experiment/Experiment.kt) |

**Note on `repetitions = 1`:** `pilot.json` sets `repetitions = 3`, whereas these three configs use `repetitions = 1` because `KeywordRetriever`, `ContextAssembler`, and `FakeLlmClient` are deterministic and repeated runs would duplicate the same observation rather than add independent statistical samples.

## 4. Measurement Definitions

Keep these six quantities distinct — they occur at different pipeline stages:

| Measurement | Definition | Where to inspect |
| --- | --- | --- |
| **Evidence available in the corpus** | Whether each `expectedEvidence` entry (`path` + literal substring `contains`) exists in the pinned Git snapshot (`cf32b7c...`) for the 18 configured corpus paths. | Check with `git show cf32b7c:<path>` (manual verification) and `manifest.json` -> `sourceManifest`. |
| **Evidence ranked by the retriever** | Fragments returned with `score > 0` by `KeywordRetriever.retrieve(...)` before budget filtering. Note: `retrieval.json` stores `id`, `path`, `startLine`, `endLine`, and `score` — **not** fragment text or matched terms. | `<run-dir>/retrieval.json` (cross-reference line ranges against `git show cf32b7c:<path>`). |
| **Evidence included in the assembled context** | `expectedEvidence` entries satisfied by at least one fragment in `context.fragments` (matching both `path` and literal `contains`). | `<run-dir>/context.json` -> `context.fragments`; count in `evaluation.json` -> `evidenceFound` / `evidenceExpected`. |
| **Evidence missing from the assembled context** | `expectedEvidence` entries **not** found in any fragment of `context.fragments`, regardless of whether they were absent from the corpus, excluded at ranking, or rejected for budget/duplicate reasons. | `<run-dir>/evaluation.json` -> `missingEvidence`; cross-reference `<run-dir>/context.json` -> `context.rejected` and `retrieval.json`. |
| **Reference evidence recall** | `evidenceFound.toDouble() / evidenceExpected` computed by `AnswerEvaluator.evaluate(...)` **over `context.fragments`** (not over all ranked fragments). | `<run-dir>/evaluation.json` -> `retrievedEvidenceRecall`; `<run-dir>/summary.json` -> `evidenceRecall`. |
| **Actual context size** | `context.text.length` in UTF-16 characters, including the fragment header lines (`=== <id> | <path>:<start>-<end> | <revision> ===`). Excludes prompt template and `QUESTION:` overhead. | `<run-dir>/summary.json` -> `contextCharacters`; `<run-dir>/events.jsonl` (`context.assembled`). |

> **Important distinction:** `retrieval.json` records what was *ranked*; `retrievedEvidenceRecall` in `evaluation.json` measures what survived *into `context.fragments`*. Do not confuse evidence retrieval with semantic correctness, entailment, or successful reasoning.

## 5. Implementation References

- CLI entry point & config loading: [Main.kt](../../../../../../domains/ai/agent-runtime/src/main/kotlin/ip/logistics/ai/agent/Main.kt)
- Corpus snapshot & chunking: [Knowledge.kt](../../../../../../domains/ai/agent-runtime/src/main/kotlin/ip/logistics/ai/agent/knowledge/Knowledge.kt) (`GitKnowledgeSource`, `KnowledgeSnapshot.fragments`, `SecretFilter`)
- Lexical retrieval: [Retrieval.kt](../../../../../../domains/ai/agent-runtime/src/main/kotlin/ip/logistics/ai/agent/retrieval/Retrieval.kt) (`KeywordRetriever`)
- Budgeted context assembly: [Context.kt](../../../../../../domains/ai/agent-runtime/src/main/kotlin/ip/logistics/ai/agent/context/Context.kt) (`ContextAssembler.assemble`, `RejectedFragment`)
- Pipeline orchestration & trace writing: [Experiment.kt](../../../../../../domains/ai/agent-runtime/src/main/kotlin/ip/logistics/ai/agent/experiment/Experiment.kt) (`ExperimentRunner.run`)
- Artifact serialization: [Artifacts.kt](../../../../../../domains/ai/agent-runtime/src/main/kotlin/ip/logistics/ai/agent/observability/Artifacts.kt)
- Evidence recall computation: [Evaluation.kt](../../../../../../domains/ai/agent-runtime/src/main/kotlin/ip/logistics/ai/agent/evaluation/Evaluation.kt) (`AnswerEvaluator.evaluate`)
- Offline fixture client: [Llm.kt](../../../../../../domains/ai/agent-runtime/src/main/kotlin/ip/logistics/ai/agent/llm/Llm.kt) (`FakeLlmClient`)

## 6. Assumptions and Limitations

### Verified Facts `[OBSERVED]`
- `Main.kt` enforces `characterBudget in 100..200_000`, `repetitions in 1..10`, `timeoutSeconds in 1..300`, `linesPerChunk in 1..100`.
- `GitKnowledgeSource` reads tracked files from the pinned commit SHA (`cf32b7c...`), not the dirty working tree.
- `KeywordRetriever` excludes fragments with `score == 0` and does not inspect a fragment's `documentHash` or headings specially — it tokenizes `path + "\n" + content`.
- `ContextAssembler.assemble(...)` iterates ranked fragments sequentially, marks oversized ones as `RejectedFragment(id, "budget")`, and **continues** checking later fragments (smaller lower-ranked fragments can still be included if they fit).
- Output batch directories are generated with random UUIDs under `domains/ai/agent-runtime/build/lab-runs/<batch-id>/` (gitignored); there is no CLI flag to specify a custom batch name.
- `FakeLlmClient` always returns an abstaining JSON object (`claims: []`, `conflicts: []`, `unknowns: [...]`) with `usage = null`.

### Assumptions & Known Gaps `[ASSUMED]` / `[UNVERIFIED]`
- **Build environment:** On 2026-12-28 ([verification.md](../../verification.md)), local Gradle `9.8.0` could not resolve the Kotlin `2.2.20` Gradle plugin due to environment network restrictions. Whether `./gradlew -p domains/ai/agent-runtime run` succeeds in the human's environment is **not verified** here.
- **Draft dataset:** `experiments/datasets/shipment.json` has `reviewStatus: "draft"`. `run fake` allows draft datasets (`run openai` blocks them). `KR-001`'s two `expectedEvidence` anchors are treated as the reference definition for this experiment, not as an exhaustive list of all relevant evidence in the repository.
- **Secondary-source corpus:** The 18-file corpus includes synthesized summaries under `domains/shipping/shipment/.ai/knowledge/*.md` alongside primary ADRs and Kotlin files.
- **Trace verbosity:** `retrieval.json` omits fragment text and matched query terms, so diagnosing why a fragment scored higher/lower requires inspecting source files at `cf32b7c` (or reading `KeywordRetriever.terms(...)`).
- **Single case:** Studying only `KR-001` cannot generalize to all question types, retrieval strategies, or real-model behavior.
