package ip.logistics.ai.agent.observability

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import ip.logistics.ai.agent.knowledge.SecretFilter
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.time.Instant

class Artifacts(val directory: Path, private val filter: SecretFilter) {
    private val mapper = jacksonObjectMapper()
    init {
        Files.createDirectories(directory.parent)
        Files.createDirectory(directory)
    }
    fun json(name: String, value: Any) {
        val json = mapper.writerWithDefaultPrettyPrinter().writeValueAsString(value)
        // Reject rather than mutate serialized JSON (which could make it invalid).
        filter.requireSafe(json)
        Files.writeString(directory.resolve(name), json + "\n", StandardOpenOption.CREATE_NEW)
    }
    fun event(name: String, data: Map<String, Any?> = emptyMap()) {
        val line = mapper.writeValueAsString(mapOf("event" to name, "time" to Instant.now().toString(), "data" to data))
        filter.requireSafe(line)
        Files.writeString(directory.resolve("events.jsonl"), line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND)
    }
}
