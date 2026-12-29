# EXP-AI-001 — Human Investigation Guide

Open-ended questions to guide your walkthrough of the runtime and the generated traces. **Answers are intentionally omitted** — use the referenced files and your run artifacts to investigate them yourself.

---

## 1. Where knowledge originates
- Which exact files and Git state does the laboratory read, and how does it avoid reading uncommitted local edits?
  - Inspect: `GitKnowledgeSource.load(...)` in [Knowledge.kt](../../../../../../domains/ai/agent-runtime/src/main/kotlin/ip/logistics/ai/agent/knowledge/Knowledge.kt), `corpus` and `revision` in [exp-ai-001-budget-16000.json](../../../../../../domains/ai/agent-runtime/experiments/configurations/exp-ai-001-budget-16000.json), and `sourceManifest` in `<run-id>/manifest.json`.
- How could the presence of both primary sources and synthesized summaries in `corpus` affect what you conclude about retrieval?
- What transformations (if any) happen between `git show` and the stored `KnowledgeDocument.content`?
  - Inspect: `SecretFilter.sanitize(...)` in [Knowledge.kt](../../../../../../domains/ai/agent-runtime/src/main/kotlin/ip/logistics/ai/agent/knowledge/Knowledge.kt) and the `redacted` flag in `<run-id>/manifest.json`.

## 2. How documents become fragments
- How are documents split into fragments, how are empty fragments handled, and how are fragment IDs and line coordinates computed?
  - Inspect: `KnowledgeSnapshot.fragments(...)` in [Knowledge.kt](../../../../../../domains/ai/agent-runtime/src/main/kotlin/ip/logistics/ai/agent/knowledge/Knowledge.kt).
- Could an expected anchor span a fragment boundary or be affected by `linesPerChunk`? How would you check?

## 3. How keyword retrieval ranks fragments
- Which text fields feed into fragment tokenization, and how are identifiers (camelCase, punctuation, short tokens, stopwords) transformed into terms?
  - Inspect: `KeywordRetriever.terms(...)` and `KeywordRetriever.retrieve(...)` in [Retrieval.kt](../../../../../../domains/ai/agent-runtime/src/main/kotlin/ip/logistics/ai/agent/retrieval/Retrieval.kt).
- What determines the score of a fragment, when is a fragment excluded before context assembly, and how are ties broken?
- Inspect `<run-id>/retrieval.json` alongside the `KR-001` question string in [shipment.json](../../../../../../domains/ai/agent-runtime/experiments/datasets/shipment.json). Which fragments sit near the top of the ranking, and what terms do they share with the question?

## 4. How the context assembler selects and rejects fragments
- What exact characters count against `characterBudget`, and what text is **outside** the budget?
  - Inspect: `ContextAssembler.assemble(...)` in [Context.kt](../../../../../../domains/ai/agent-runtime/src/main/kotlin/ip/logistics/ai/agent/context/Context.kt) and `ExperimentRunner.run(...)` in [Experiment.kt](../../../../../../domains/ai/agent-runtime/src/main/kotlin/ip/logistics/ai/agent/experiment/Experiment.kt) (`exactPrompt` in `<run-id>/context.json`).
- When a ranked fragment does not fit in the remaining budget, does assembly stop or continue checking later fragments? What effect could that have on the final selected set?
- Compare `context.rejected` and `context.fragments` across Variants A, B, and C.

## 5. How evidence recall is calculated
- What exact condition counts an `expectedEvidence` entry as "found"?
  - Inspect: `AnswerEvaluator.evaluate(...)` in [Evaluation.kt](../../../../../../domains/ai/agent-runtime/src/main/kotlin/ip/logistics/ai/agent/evaluation/Evaluation.kt).
- What is the difference between a fragment being *ranked*, being *selected in context*, and *semantically supporting an answer*?
- What does `retrievedEvidenceRecall` measure (and what does it miss) when multiple files contain overlapping statements about the same fact?

## 6. Where and why expected evidence may be lost
- For each anchor listed in `KR-001` (`results-template.md`), trace its path through all four stages:
  1. Available in pinned corpus snapshot (`git show cf32b7c:<path>`)?
  2. Present in `retrieval.json` (and at what rank/score)?
  3. Present in `context.fragments` or in `context.rejected` (and with what reason)?
  4. Counted in `evaluation.json` -> `evidenceFound` or `missingEvidence`?
- If an anchor is missing at any budget, which pipeline stage lost it, and what controlled follow-up experiment would isolate that cause?
- What artifact data is **missing** from `retrieval.json` / `context.json` that would make this investigation easier or harder?
