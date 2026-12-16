package com.jancoo.hebrewlearning.adaptive

/** Study exposure is not knowledge evidence. Review both skills, without
 * treating recognition as recall or silently converting a view to success. */
internal object StudyPlanner {
    fun plan(ids: List<String>, history: List<Evidence>, viewedAt: Map<String, Long>,
             preferred: Set<String>, now: Long, lastWord: String? = null,
             difficulty: NewWordDifficulty? = null): List<String> {
        val states = ReviewPolicy.states(history)
        val eligible = ids.distinct()
        val candidates = eligible.filter { it != lastWord }.ifEmpty { eligible }
        fun skills(id: String) = listOfNotNull(states[id to Skill.RECOGNITION], states[id to Skill.RECALL])
        fun weakest(id: String) = skills(id).minOfOrNull { it.streak } ?: 0
        fun due(id: String) = skills(id).minOfOrNull { it.dueMs } ?: Long.MAX_VALUE
        val review = candidates.filter { due(it) <= now }
            .sortedWith(compareBy<String> { weakest(it) }.thenBy { due(it) }.thenBy { viewedAt[it] ?: 0 })
        val unseen = candidates.filter { it !in viewedAt && skills(it).isEmpty() }
        val remaining = candidates.filterNot { it in review || it in unseen }
            .sortedWith(compareBy<String> { viewedAt[it] ?: 0 }.thenBy { weakest(it) }.thenBy { due(it) })
        val newCount = if (review.isEmpty() && remaining.isEmpty()) 10 else 3
        val fresh = difficulty?.rank(unseen, states, newCount, history)
            ?: unseen.sortedBy { if (it in preferred) 0 else 1 }
        val first = review.take(10 - minOf(newCount, fresh.size))
        // Fill available slots with other unseen words rather than repeat recently
        // viewed words merely to enforce a quota in a small category.
        return (first + fresh.take(newCount) + review.drop(first.size) + remaining + fresh.drop(newCount)).take(10)
    }
}
