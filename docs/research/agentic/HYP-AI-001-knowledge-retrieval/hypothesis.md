# HYP-AI-001: Knowledge retrieval strategy and engineering answers

**Status:** proposed; real-model experiment not executed.

**Driver:** Engineering agents must answer from repository evidence, preserve conflicts and uncertainty, and avoid treating old documents as runtime facts.

**Hypothesis:** Selective keyword retrieval can reduce context size or increase useful evidence coverage under a fixed character budget without lowering human-assessed correctness and grounding. The competing hypothesis is that selective retrieval loses essential context or contradicting sources and increases unsupported conclusions.

Falsifying observations include lower evidence recall, worse semantic review, or no practical context/cost improvement for keyword retrieval. Results that vary substantially across repetitions or cases are inconclusive. The primary deliverable is reproducible evidence, not a preferred retrieval strategy.
