package ip.logistics.ai.agent

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import ip.logistics.ai.agent.context.ContextAssembler
import ip.logistics.ai.agent.evaluation.Dataset
import ip.logistics.ai.agent.experiment.ExperimentConfig
import ip.logistics.ai.agent.experiment.ExperimentRunner
import ip.logistics.ai.agent.experiment.RunSummary
import ip.logistics.ai.agent.knowledge.GitKnowledgeSource
import ip.logistics.ai.agent.knowledge.SecretFilter
import ip.logistics.ai.agent.knowledge.sha256
import ip.logistics.ai.agent.llm.FakeLlmClient
import ip.logistics.ai.agent.llm.OpenAiLlmClient
import ip.logistics.ai.agent.observability.Artifacts
import ip.logistics.ai.agent.retrieval.*
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import kotlin.system.exitProcess

private val mapper = jacksonObjectMapper()
private fun rootOf(start: Path): Path = generateSequence(start.toAbsolutePath().normalize()) { it.parent }
    .firstOrNull { Files.exists(it.resolve(".git")) } ?: error("No Git repository found")

fun main(args: Array<String>) {
    if (args.isEmpty() || args[0] == "help") {
        println("Commands: retrieve <direct|keyword> <question> | run <fake|openai> [case-id|all] [direct|keyword|both]")
        println("Optional environment: LAB_CONFIG, LAB_DATASET (file paths); OPENAI_API_KEY (openai only).")
        return
    }
    try {
        val root = rootOf(Path.of("."))
        val lab = root.resolve("domains/ai/agent-runtime")
        val configPath = System.getenv("LAB_CONFIG")?.let(Path::of) ?: lab.resolve("experiments/configurations/pilot.json")
        val config: ExperimentConfig = mapper.readValue(Files.readString(configPath))
        require(config.characterBudget in 100..200_000 && config.repetitions in 1..10 &&
            config.timeoutSeconds in 1..300 && config.linesPerChunk in 1..100)
        val secret = System.getenv("OPENAI_API_KEY")
        val filter = SecretFilter(secret)
        val snapshot = GitKnowledgeSource(root, filter).load(config.revision, config.corpus)
        val direct = DirectContextRetriever()
        val keyword = KeywordRetriever()
        fun strategy(name: String): KnowledgeRetriever = when (name) {
            "direct" -> direct
            "keyword" -> keyword
            else -> error("Unknown strategy")
        }
        when (args[0]) {
            "retrieve" -> {
                require(args.size >= 3)
                val question = args.drop(2).joinToString(" ")
                filter.requireSafe(question)
                val ranked = strategy(args[1]).retrieve(RetrievalRequest(question, snapshot.fragments(config.linesPerChunk)))
                val context = ContextAssembler().assemble(ranked, config.characterBudget)
                val json = mapper.writerWithDefaultPrettyPrinter().writeValueAsString(mapOf(
                    "revision" to snapshot.revision, "strategy" to ranked.strategy,
                    "ranking" to ranked.ranked.map { mapOf("id" to it.fragment.id, "score" to it.score, "path" to it.fragment.path) },
                    "context" to context))
                filter.requireSafe(json)
                println(json)
            }
            "run" -> {
                require(args.size in 2..4)
                val datasetPath = System.getenv("LAB_DATASET")?.let(Path::of) ?: lab.resolve("experiments/datasets/shipment.json")
                val datasetText = Files.readString(datasetPath)
                val dataset: Dataset = mapper.readValue(datasetText)
                require(dataset.revision == config.revision) { "Dataset revision mismatch" }
                require(dataset.cases.isNotEmpty() && dataset.cases.map { it.id }.distinct().size == dataset.cases.size)
                val mode = args[1]
                val client = when (mode) {
                    "fake" -> FakeLlmClient()
                    "openai" -> {
                        require(dataset.reviewStatus == "approved") { "Human dataset approval required before paid runs" }
                        OpenAiLlmClient(secret?.takeIf { it.isNotBlank() } ?: error("Missing OPENAI_API_KEY"))
                    }
                    else -> error("Unknown provider")
                }
                val requested = args.getOrNull(2) ?: "all"
                val cases = dataset.cases.filter { requested == "all" || it.id == requested }
                require(cases.isNotEmpty())
                val names = args.getOrNull(3) ?: "both"
                val strategies = if (names == "both") listOf(direct, keyword) else listOf(strategy(names))
                val output = lab.resolve("build/lab-runs").resolve(UUID.randomUUID().toString())
                val batch = Artifacts(output, filter)
                val codeRoot = lab.resolve("src/main/kotlin")
                val harnessHash = sha256(Files.walk(codeRoot).use { paths ->
                    paths.filter { Files.isRegularFile(it) }.sorted().toList().joinToString("\n") {
                        codeRoot.relativize(it).toString() + ":" + sha256(Files.readString(it))
                    }
                } + "\n" + sha256(Files.readString(lab.resolve("build.gradle.kts"))))
                batch.json("batch.json", mapOf("provider" to mode, "config" to config, "datasetHash" to sha256(datasetText),
                    "datasetReviewStatus" to dataset.reviewStatus, "localHarnessSourceHash" to harnessHash, "caseIds" to cases.map { it.id },
                    "strategies" to strategies.map { it.id }, "plannedRuns" to cases.size * strategies.size * config.repetitions))
                val runner = ExperimentRunner(client, filter, mode)
                val summaries = mutableListOf<RunSummary>()
                for (repeat in 1..config.repetitions) for ((index, case) in cases.withIndex()) {
                    val ordered = if ((repeat + index) % 2 == 0) strategies else strategies.reversed()
                    for (s in ordered) summaries += runner.run(output, snapshot, config, case, s, repeat)
                }
                batch.json("comparison.json", summaries)
                val report = buildString {
                    appendLine("# Comparison (human semantic review pending)")
                    appendLine("Provider: $mode; planned and completed artifacts: ${summaries.size}.")
                    appendLine("Fake-mode values are fixture diagnostics, not model measurements.")
                    appendLine("| Strategy | Runs | Valid structure | Avg reference recall | Avg context chars |")
                    appendLine("|---|---:|---:|---:|---:|")
                    for ((name, runs) in summaries.groupBy { it.strategy }) {
                        val recall = runs.mapNotNull { it.evidenceRecall }.takeIf { it.isNotEmpty() }?.average()
                        appendLine("| $name | ${runs.size} | ${runs.count { it.structuralValid == true }} | $recall | ${runs.map { it.contextCharacters }.average()} |")
                    }
                    appendLine("Individual elapsed times and token usage: comparison.json (missing values stay null).")
                }
                Files.writeString(output.resolve("comparison.md"), report)
                println("Experiment artifacts: $output")
                if (summaries.any { it.outcome != "completed" }) exitProcess(2)
            }
            else -> error("Unknown command")
        }
    } catch (e: Exception) {
        // Do not emit exception bodies; paths, provider bodies and user input can contain credentials.
        System.err.println("Laboratory command failed (${e.javaClass.simpleName}). Check the documented inputs and local artifacts.")
        exitProcess(1)
    }
}
