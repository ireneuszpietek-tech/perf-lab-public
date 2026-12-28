package ip.logistics.ai.agent.retrieval

import ip.logistics.ai.agent.knowledge.Fragment
import java.util.Locale

data class RetrievalRequest(val question: String, val fragments: List<Fragment>)
data class RankedFragment(val fragment: Fragment, val score: Int)
data class RetrievalResult(val strategy: String, val ranked: List<RankedFragment>)
interface KnowledgeRetriever {
    val id: String
    fun retrieve(request: RetrievalRequest): RetrievalResult
}
class DirectContextRetriever : KnowledgeRetriever {
    override val id = "direct-v1"
    override fun retrieve(request: RetrievalRequest) = RetrievalResult(id,
        request.fragments.sortedWith(compareBy({ it.path }, { it.startLine })).map { RankedFragment(it, 0) })
}
class KeywordRetriever : KnowledgeRetriever {
    override val id = "keyword-v1"
    private val stop = setOf("a", "an", "the", "is", "are", "of", "to", "in", "what", "does", "how", "and", "for", "can", "which", "with")
    private fun terms(text: String) = Regex("[A-Za-z0-9]+").findAll(
        text.replace(Regex("([a-z0-9])([A-Z])"), "$1 $2").lowercase(Locale.ROOT))
        .map { it.value }.filter { it.length > 1 && it !in stop }.toSet()
    override fun retrieve(request: RetrievalRequest): RetrievalResult {
        val query = terms(request.question)
        return RetrievalResult(id, request.fragments.map {
            RankedFragment(it, query.intersect(terms(it.path + "\n" + it.content)).size)
        }.filter { it.score > 0 }.sortedWith(compareByDescending<RankedFragment> { it.score }
            .thenBy { it.fragment.path }.thenBy { it.fragment.startLine }))
    }
}
