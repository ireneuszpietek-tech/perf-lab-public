package ip.logistics.ai.agent.knowledge

import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Path
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray(UTF_8)).joinToString("") { "%02x".format(it) }

/** Defense in depth for the reviewed, explicit corpus, not a general secret scanner. */
class SecretFilter(private val knownSecret: String? = null) {
    private val patterns = listOf(
        Regex("""(?i)(\b(?:password|passwd|api[_-]?key|secret|access[_-]?token)\s*[:=]\s*)[^\s,;\["\\]+"""),
        Regex("""\b(?:sk-[A-Za-z0-9_-]{10,}|gh[pousr]_[A-Za-z0-9_]{10,}|[A-Fa-f0-9]{32})\b"""),
        Regex("""\beyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\b"""),
        Regex("""(?i)(Bearer\s+)[A-Za-z0-9._-]{12,}""")
    )
    fun sanitize(text: String): String {
        var result = if (!knownSecret.isNullOrEmpty()) text.replace(knownSecret, "[REDACTED]") else text
        for (pattern in patterns) result = pattern.replace(result) { match ->
            if (match.value.endsWith("[REDACTED]")) match.value else (match.groupValues.getOrNull(1) ?: "") + "[REDACTED]"
        }
        return result
    }
    fun requireSafe(text: String) {
        require(sanitize(text) == text) { "Potential credential in input; remove it before execution." }
    }
}

data class KnowledgeDocument(val path: String, val revision: String, val contentHash: String,
                             val content: String, val redacted: Boolean = false)
data class Fragment(val id: String, val path: String, val revision: String, val startLine: Int,
                    val endLine: Int, val content: String, val documentHash: String, val contentHash: String)
data class KnowledgeSnapshot(val revision: String, val documents: List<KnowledgeDocument>) {
    fun fragments(linesPerChunk: Int = 24): List<Fragment> {
        require(linesPerChunk > 0)
        return documents.flatMap { doc ->
            doc.content.split("\n").chunked(linesPerChunk).mapIndexedNotNull { index, lines ->
                val body = lines.joinToString("\n")
                if (body.isBlank()) null else {
                    val start = index * linesPerChunk + 1
                    val end = start + lines.size - 1
                    val hash = sha256(body)
                    Fragment("src-" + sha256("${doc.revision}:${doc.path}:$start:$end:$hash").take(24),
                        doc.path, doc.revision, start, end, body, doc.contentHash, hash)
                }
            }
        }
    }
}

class GitKnowledgeSource(private val root: Path, private val filter: SecretFilter) {
    fun load(revision: String, paths: List<String>): KnowledgeSnapshot {
        require(revision.matches(Regex("[a-f0-9]{40}"))) { "Use a full Git commit SHA." }
        require(git("rev-parse", "--verify", "$revision^{commit}").trim() == revision)
        require(paths.isNotEmpty() && paths.distinct().size == paths.size)
        val docs = paths.sorted().map { path ->
            require(path.matches(Regex("[A-Za-z0-9_./:-]+")) && !path.startsWith("/") &&
                path.split("/").none { it == ".." || it == "." || it.startsWith(".git") } &&
                (path.startsWith("domains/shipping/shipment/") || path.startsWith("docs/") ||
                    path.startsWith("platform-spring-boot/") || path.startsWith("libs/public-id-codec/")) &&
                path.substringAfterLast('.').lowercase() in setOf("md", "kt", "xml")) { "Disallowed corpus path" }
            val entry = git("ls-tree", revision, "--", path).trim()
            require(entry.startsWith("100644 blob ") || entry.startsWith("100755 blob ")) { "Expected tracked regular file" }
            val raw = git("show", "$revision:$path")
            require(raw.length <= 1_000_000) { "Source too large" }
            val safe = filter.sanitize(raw)
            KnowledgeDocument(path, revision, sha256(safe), safe, raw != safe)
        }
        return KnowledgeSnapshot(revision, docs)
    }

    private fun git(vararg args: String): String {
        val p = ProcessBuilder(listOf("git", "-C", root.toString()) + args)
            .redirectError(ProcessBuilder.Redirect.DISCARD).start()
        val future = java.util.concurrent.CompletableFuture.supplyAsync { p.inputStream.readNBytes(4_000_001) }
        try {
            check(p.waitFor(15, TimeUnit.SECONDS) && p.exitValue() == 0) { "Git source operation failed" }
            val bytes = future.get(5, TimeUnit.SECONDS)
            require(bytes.size <= 4_000_000) { "Git output too large" }
            return String(bytes, UTF_8)
        } finally { if (p.isAlive) p.destroyForcibly() }
    }
}
