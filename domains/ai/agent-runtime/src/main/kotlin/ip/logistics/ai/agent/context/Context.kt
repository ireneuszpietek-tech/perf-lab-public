package ip.logistics.ai.agent.context

import ip.logistics.ai.agent.knowledge.Fragment
import ip.logistics.ai.agent.retrieval.RetrievalResult

data class RejectedFragment(val id: String, val reason: String)
data class AssembledContext(val fragments: List<Fragment>, val text: String,
                            val characterBudget: Int, val rejected: List<RejectedFragment>)
class ContextAssembler {
    fun assemble(retrieval: RetrievalResult, budget: Int): AssembledContext {
        require(budget > 0)
        val used = mutableSetOf<String>()
        val selected = mutableListOf<Fragment>()
        val rejected = mutableListOf<RejectedFragment>()
        val text = StringBuilder()
        for ((fragment, _) in retrieval.ranked) {
            val block = "\n=== ${fragment.id} | ${fragment.path}:${fragment.startLine}-${fragment.endLine} | ${fragment.revision} ===\n${fragment.content}\n"
            when {
                !used.add(fragment.id) -> rejected.add(RejectedFragment(fragment.id, "duplicate"))
                block.length > budget - text.length -> rejected.add(RejectedFragment(fragment.id, "budget"))
                else -> { text.append(block); selected.add(fragment) }
            }
        }
        return AssembledContext(selected, text.toString(), budget, rejected)
    }
}
