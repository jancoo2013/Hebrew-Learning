package com.jancoo.hebrewlearning.adaptive

/** Study exposure is not knowledge evidence. Review both skills, without
 * treating recognition as recall or silently converting a view to success. */
internal object StudyPlanner {
    fun plan(ids: List<String>, history: List<Evidence>, viewedAt: Map<String, Long>,
             preferred: Set<String>, now: Long, lastWord: String? = null,
             difficulty: NewWordDifficulty? = null, storyFocus: Set<String> = emptySet()): List<String> {
        val states = ReviewPolicy.states(history)
        val eligible = ids.distinct()
        val candidates = eligible.filter { it != lastWord }.ifEmpty { eligible }
        fun skills(id: String) = listOfNotNull(states[id to Skill.RECOGNITION], states[id to Skill.RECALL])
        fun weakest(id: String) = skills(id).minOfOrNull { it.streak } ?: 0
        fun due(id: String) = skills(id).minOfOrNull { it.dueMs } ?: Long.MAX_VALUE
        // Explicit errors/reveals identify material worth studying immediately,
        // without changing the spaced schedule or treating ASR uncertainty as an error.
        val weakness = history.asSequence().filter {
            it.skill in setOf(Skill.RECOGNITION, Skill.RECALL) &&
                it.outcome in setOf(Outcome.CORRECT, Outcome.INCORRECT, Outcome.HINTED, Outcome.REVEALED)
        }.sortedBy { it.atMs }.associateBy { it.wordId to it.skill }
        fun needsStudy(id: String) = listOf(Skill.RECOGNITION, Skill.RECALL).any { skill ->
            weakness[id to skill]?.outcome in setOf(Outcome.INCORRECT, Outcome.HINTED, Outcome.REVEALED)
        }
        val review = candidates.filter { due(it) <= now || needsStudy(it) }
            .sortedWith(compareBy<String> { weakest(it) }.thenBy { due(it) }.thenBy { viewedAt[it] ?: 0 })
        val unseen = candidates.filter { it !in viewedAt && skills(it).isEmpty() }
        val remaining = candidates.filterNot { it in review || it in unseen }
            .sortedWith(compareBy<String> { viewedAt[it] ?: 0 }.thenBy { weakest(it) }.thenBy { due(it) })
        // Confirmed receptive familiarity is sufficient to defer a passive card,
        // never to mark unaided spoken recall or pronunciation as mastered.
        val (deferred, ordinary) = remaining.partition { id ->
            val recognition = states[id to Skill.RECOGNITION]
            recognition != null && recognition.streak >= 2 && recognition.dueMs > now
        }
        val newCount = if (review.isEmpty() && ordinary.isEmpty()) 10 else 3
        val fresh = difficulty?.rank(unseen, states, newCount, history)
            ?: unseen.sortedBy { if (it in preferred) 0 else 1 }
        val priority = StoryPolicy.promote(fresh, storyFocus, 2) { it }
        val usedFocus = priority.take(newCount).count { it in storyFocus }
        val priorityReview = StoryPolicy.promote(review, storyFocus, (2 - usedFocus).coerceAtLeast(0)) { it }
        val first = priorityReview.take(10 - minOf(newCount, priority.size))
        // Fill available slots with other unseen words rather than repeat recently
        // viewed words merely to enforce a quota in a small category.
        return (first + priority.take(newCount) + priorityReview.drop(first.size) + ordinary +
            priority.drop(newCount) + deferred).take(10)
    }
}
