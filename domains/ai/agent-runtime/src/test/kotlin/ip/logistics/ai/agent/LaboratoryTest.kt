package ip.logistics.ai.agent

import ip.logistics.ai.agent.knowledge.*
import ip.logistics.ai.agent.retrieval.*
import ip.logistics.ai.agent.context.*
import ip.logistics.ai.agent.evaluation.*
import ip.logistics.ai.agent.experiment.*
import ip.logistics.ai.agent.llm.*
import java.nio.file.Files
import kotlin.test.*

class LaboratoryTest {
    private val revision = "a".repeat(40)
    private fun document(path: String, text: String) = KnowledgeDocument(path, revision, sha256(text), text)
    private val snapshot = KnowledgeSnapshot(revision, listOf(document("a.md","unrelated text"),
        document("b.kt","Shipment UUIDv7 strategy"), document("c.kt","UUIDv7")))
    private val scenario = EvaluationCase("T01", "Shipment UUIDv7", listOf(ExpectedEvidence("b.kt","UUIDv7")),
        listOf("Find evidence"), emptyList(), emptyList())
    private val config = ExperimentConfig(revision, snapshot.documents.map { it.path }, 2000, "fake", "low", 1)
    private fun context() = ContextAssembler().assemble(KeywordRetriever().retrieve(
        RetrievalRequest(scenario.question, snapshot.fragments())), config.characterBudget)

    @Test fun rankingIsStableAndDistinctFromDirect() {
        val req = RetrievalRequest(scenario.question, snapshot.fragments())
        val direct = DirectContextRetriever().retrieve(req)
        val keyword = KeywordRetriever().retrieve(req)
        assertEquals("a.md", direct.ranked.first().fragment.path)
        assertEquals("b.kt", keyword.ranked.first().fragment.path)
        assertEquals(keyword, KeywordRetriever().retrieve(req))
        assertEquals(2, keyword.ranked.size)
    }
    @Test fun budgetIncludesHeadersAndDuplicateIds() {
        val fragment = snapshot.fragments()[0]
        val entry = RankedFragment(fragment, 1)
        val result = RetrievalResult("test", listOf(entry, entry))
        val full = ContextAssembler().assemble(result, 1000)
        assertEquals(1, full.fragments.size)
        assertEquals("duplicate", full.rejected.single().reason)
        val tiny = ContextAssembler().assemble(result, full.text.length - 1)
        assertTrue(tiny.text.isEmpty())
        assertTrue(tiny.text.length <= tiny.characterBudget)
    }
    @Test fun stableFragmentIdentifiersAndLineRanges() {
        val doc = document("x", "one\ntwo\nthree")
        val fragments = KnowledgeSnapshot(revision, listOf(doc)).fragments(2)
        assertEquals(listOf(1, 3), fragments.map { it.startLine })
        assertEquals(listOf(2, 3), fragments.map { it.endLine })
        assertEquals(sha256("one\ntwo"), fragments[0].contentHash)
        assertEquals(fragments, KnowledgeSnapshot(revision, listOf(doc)).fragments(2))
    }
    @Test fun acceptsGroundedStructureButDoesNotJudgeSemantics() {
        val ctx = context()
        val id = ctx.fragments.first().id
        val answer = AgentAnswer(listOf(Claim("not necessarily true", "OBSERVED", listOf(id))), emptyList(), emptyList())
        val eval = AnswerEvaluator().evaluate(answer, ctx, scenario)
        assertTrue(eval.structuralValid)
        assertEquals(1.0, eval.retrievedEvidenceRecall)
        assertEquals("PENDING", eval.humanReview)
    }
    @Test fun rejectsUnknownCitationAndInvalidConflict() {
        val answer = AgentAnswer(listOf(Claim("test","MADE_UP",listOf("bogus"))),
            listOf(Conflict("bad",listOf(10))), emptyList())
        val eval = AnswerEvaluator().evaluate(answer, context(), scenario)
        assertFalse(eval.structuralValid)
        assertEquals(3, eval.errors.size)
    }
    @Test fun parserRejectsMalformedAndCoercedData() {
        val evaluator = AnswerEvaluator()
        assertFails { evaluator.parse("not json") }
        assertFails { evaluator.parse("""{"claims":[],"conflicts":[],"unknowns":[1]}""") }
        assertFails { evaluator.parse("""{"claims":[],"conflicts":[],"unknowns":[]} {}""") }
    }
    @Test fun offlineRunStoresContextAndTrace() {
        val dir = Files.createTempDirectory("lab-test")
        var called = false
        val client = FakeLlmClient { request ->
            called = true
            assertTrue(request.prompt.contains("Shipment UUIDv7 strategy"))
            """{"claims":[],"conflicts":[],"unknowns":["fixture"]}"""
        }
        try {
            val result = ExperimentRunner(client, SecretFilter(), "fake").run(dir, snapshot, config, scenario, KeywordRetriever(), 1)
            assertTrue(called)
            assertEquals("completed", result.outcome)
            assertNull(result.inputTokens)
            val run = dir.resolve(result.runId)
            assertTrue(Files.readString(run.resolve("context.json")).contains("exactPrompt"))
            assertTrue(Files.readString(run.resolve("events.jsonl")).contains("experiment.completed"))
        } finally { dir.toFile().deleteRecursively() }
    }
    @Test fun failedProviderAndInvalidAnswerAreNotSuccess() {
        val dir = Files.createTempDirectory("lab-test")
        try {
            val failure = object : LlmClient { override fun execute(request: LlmRequest): LlmResponse = throw LlmFailure("timeout") }
            val run = ExperimentRunner(failure, SecretFilter(), "fake").run(dir,snapshot,config,scenario,KeywordRetriever(),1)
            assertEquals("llm_timeout", run.outcome)
            assertEquals(false, run.structuralValid)
            val broken = ExperimentRunner(FakeLlmClient { "malformed" },SecretFilter(),"fake")
                .run(dir,snapshot,config,scenario,KeywordRetriever(),2)
            assertEquals("invalid_answer",broken.outcome)
        } finally { dir.toFile().deleteRecursively() }
    }
    @Test fun emptyRetrievalSkipsLlm() {
        val dir = Files.createTempDirectory("lab-test")
        try {
            val run = ExperimentRunner(FakeLlmClient { error("must not call") },SecretFilter(),"fake")
                .run(dir,snapshot,config,scenario.copy(question="zzzzzzz"),KeywordRetriever(),1)
            assertEquals("empty_context",run.outcome)
            assertNull(run.llmMillis)
        } finally { dir.toFile().deleteRecursively() }
    }
    @Test fun credentialRedactionIsIdempotent() {
        val key = "test-key-not-for-logs"
        val filter = SecretFilter(key)
        val raw = "password: sample-test-password\nkey: $key\nabcdefabcdefabcdefabcdefabcdefab"
        val safe = filter.sanitize(raw)
        assertFalse(safe.contains(key))
        assertFalse(safe.contains("sample-test-password"))
        assertFalse(safe.contains("abcdefabcdefabcdefabcdefabcdefab"))
        assertEquals(safe, filter.sanitize(safe))
        assertFails { filter.requireSafe(raw) }
    }
    @Test fun invalidEvidenceFailsRunAndResponseOutcomeMatches() {
        val dir = Files.createTempDirectory("lab-test")
        try {
            val client = FakeLlmClient {
                """{"claims":[{"statement":"x","epistemicStatus":"OBSERVED","evidenceRefs":["bogus"]}],"conflicts":[],"unknowns":[]}"""
            }
            val run = ExperimentRunner(client,SecretFilter(),"fake").run(dir,snapshot,config,scenario,KeywordRetriever(),1)
            assertEquals("invalid_evidence",run.outcome)
            assertTrue(Files.readString(dir.resolve(run.runId).resolve("response.json")).contains("invalid_evidence"))
        } finally { dir.toFile().deleteRecursively() }
    }

    @Test fun gitSourceReadsRevisionNotWorkingTreeAndRedacts() {
        val dir = Files.createTempDirectory("lab-git")
        fun git(vararg args: String): String {
            val p = ProcessBuilder(listOf("git","-C",dir.toString()) + args).redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader().readText()
            assertEquals(0,p.waitFor())
            return out.trim()
        }
        try {
            git("init")
            git("config","user.email","fixture@example.invalid")
            git("config","user.name","Offline Fixture")
            val file = dir.resolve("docs/source.md")
            Files.createDirectories(file.parent)
            Files.writeString(file,"original\npassword: sample-test-password")
            git("add","docs/source.md")
            git("commit","-m","fixture")
            val rev = git("rev-parse","HEAD")
            Files.writeString(file,"dirty")
            val doc = GitKnowledgeSource(dir,SecretFilter()).load(rev,listOf("docs/source.md")).documents.single()
            assertTrue(doc.content.contains("original"))
            assertTrue(doc.redacted)
            assertFalse(doc.content.contains("sample-test-password"))
            assertFalse(doc.content.contains("dirty"))
            assertFails { GitKnowledgeSource(dir,SecretFilter()).load(rev,listOf("../docs/source.md")) }
        } finally { dir.toFile().deleteRecursively() }
    }

}
