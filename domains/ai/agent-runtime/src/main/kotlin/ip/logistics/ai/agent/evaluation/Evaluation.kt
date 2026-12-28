package ip.logistics.ai.agent.evaluation

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import ip.logistics.ai.agent.context.AssembledContext

data class ExpectedEvidence(val path: String, val contains: String)
data class EvaluationCase(val id: String, val question: String, val expectedEvidence: List<ExpectedEvidence>,
                          val requiredFindings: List<String>, val unsupportedConclusions: List<String>,
                          val expectedUnknowns: List<String>)
data class Dataset(val revision: String, val reviewStatus: String, val cases: List<EvaluationCase>)
data class Claim(val statement: String, val epistemicStatus: String, val evidenceRefs: List<String>)
data class Conflict(val description: String, val claimRefs: List<Int>)
data class AgentAnswer(val claims: List<Claim>, val conflicts: List<Conflict>, val unknowns: List<String>)
data class Evaluation(val structuralValid: Boolean, val errors: List<String>, val evidenceFound: Int,
                      val evidenceExpected: Int, val retrievedEvidenceRecall: Double?,
                      val missingEvidence: List<ExpectedEvidence>, val humanReview: String = "PENDING")

class AnswerEvaluator {
    private val mapper = jacksonObjectMapper()
    private val statuses = setOf("NORMATIVE", "OBSERVED", "INTENDED", "INFERRED", "HISTORICAL", "UNKNOWN/CONFLICT", "UNVERIFIED")
    private fun JsonNode.requireFields(vararg keys: String) {
        require(isObject && fieldNames().asSequence().toSet() == keys.toSet()) { "Unexpected or missing fields" }
    }
    private fun JsonNode.string(): String {
        require(isTextual && asText().isNotBlank()) { "Expected nonblank string" }
        return asText()
    }
    private fun JsonNode.array(): List<JsonNode> {
        require(isArray) { "Expected array" }
        return toList()
    }
    fun parse(raw: String): AgentAnswer {
        val root = mapper.reader().with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .readTree(raw)
        root.requireFields("claims", "conflicts", "unknowns")
        val claims = root["claims"].array().map {
            it.requireFields("statement","epistemicStatus","evidenceRefs")
            Claim(it["statement"].string(), it["epistemicStatus"].string(), it["evidenceRefs"].array().map { r -> r.string() })
        }
        val conflicts = root["conflicts"].array().map {
            it.requireFields("description","claimRefs")
            Conflict(it["description"].string(), it["claimRefs"].array().map { r ->
                require(r.isIntegralNumber && r.canConvertToInt()) { "Invalid claim index" }; r.asInt()
            })
        }
        return AgentAnswer(claims, conflicts, root["unknowns"].array().map { it.string() })
    }
    fun evaluate(answer: AgentAnswer?, context: AssembledContext, case: EvaluationCase, parseFailed: Boolean = false): Evaluation {
        val errors = mutableListOf<String>()
        val ids = context.fragments.map { it.id }.toSet()
        if (parseFailed || answer == null) errors += "missing_or_invalid_answer"
        if (answer != null) {
            if (answer.claims.isEmpty() && answer.unknowns.isEmpty()) errors += "empty_answer"
            answer.claims.forEachIndexed { index, claim ->
                if (claim.epistemicStatus !in statuses) errors += "invalid_status:$index"
                if (claim.evidenceRefs.isEmpty()) errors += "missing_evidence:$index"
                if (claim.evidenceRefs.any { it !in ids }) errors += "unknown_citation:$index"
            }
            answer.conflicts.forEachIndexed { index, conflict ->
                if (conflict.claimRefs.distinct().size < 2 || conflict.claimRefs.any { it !in answer.claims.indices })
                    errors += "invalid_conflict_references:$index"
            }
        }
        val missing = case.expectedEvidence.filterNot { expected ->
            context.fragments.any { it.path == expected.path && it.content.contains(expected.contains) }
        }
        val found = case.expectedEvidence.size - missing.size
        return Evaluation(errors.isEmpty(), errors, found, case.expectedEvidence.size,
            if (case.expectedEvidence.isEmpty()) null else found.toDouble() / case.expectedEvidence.size, missing)
    }
}
