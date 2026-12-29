package ip.logistics.ai.agent.llm

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

data class LlmRequest(val model: String, val reasoningEffort: String, val prompt: String, val timeoutSeconds: Long)
data class LlmResponse(val text: String, val model: String?, val usage: Map<String, Long>?,
                       val providerResponseId: String? = null)
interface LlmClient { fun execute(request: LlmRequest): LlmResponse }
class LlmFailure(val category: String) : RuntimeException(category)
class OpenAiLlmClient(private val apiKey: String) : LlmClient {
    private val mapper = jacksonObjectMapper()
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
    override fun execute(request: LlmRequest): LlmResponse {
        val body = mapper.writeValueAsString(mapOf("model" to request.model, "input" to request.prompt,
            "reasoning" to mapOf("effort" to request.reasoningEffort), "max_output_tokens" to 2500))
        val response = try {
            http.send(HttpRequest.newBuilder(URI.create("https://api.openai.com/v1/responses"))
                .timeout(Duration.ofSeconds(request.timeoutSeconds))
                .header("Authorization", "Bearer $apiKey").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString())
        } catch (_: java.net.http.HttpTimeoutException) { throw LlmFailure("timeout") }
        catch (_: java.io.IOException) { throw LlmFailure("transport") }
        catch (_: InterruptedException) { Thread.currentThread().interrupt(); throw LlmFailure("interrupted") }
        if (response.statusCode() !in 200..299) throw LlmFailure("http_${response.statusCode()}")
        val node = try { mapper.readTree(response.body()) } catch (_: Exception) { throw LlmFailure("malformed_provider_response") }
        if (node.path("status").asText() != "completed") throw LlmFailure("incomplete_provider_response")
        val text = node.path("output").filter { it.path("type").asText() == "message" }
            .flatMap { it.path("content").toList() }.filter { it.path("type").asText() == "output_text" }
            .joinToString("\n") { it.path("text").asText() }
        val usage = node.path("usage").takeIf { it.isObject }?.fields()?.asSequence()
            ?.filter { it.value.isIntegralNumber }?.associate { it.key to it.value.asLong() }
        return LlmResponse(text, node.path("model").takeIf { it.isTextual }?.asText(), usage,
            node.path("id").takeIf { it.isTextual }?.asText())
    }
}
class FakeLlmClient(private val response: (LlmRequest) -> String = {
    """{"claims":[],"conflicts":[],"unknowns":["Offline fixture: no semantic judgment performed."]}"""
}) : LlmClient {
    override fun execute(request: LlmRequest) = LlmResponse(response(request), "fake-v1", null)
}
