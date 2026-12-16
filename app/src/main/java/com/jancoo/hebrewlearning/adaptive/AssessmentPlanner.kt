package com.jancoo.hebrewlearning.adaptive

internal data class ReviewTask(val wordId: String, val skill: Skill) {
    val key: String get() = wordId + ":" + skill.name
    companion object {
        fun fromKey(key: String): ReviewTask {
            val parts = key.split(':')
            require(parts.size == 2)
            return ReviewTask(parts[0], Skill.valueOf(parts[1]))
        }
    }
}

/** Select only supported modes. Choice questions require an explicitly curated bank.
 * No image, listening, context or pronunciation grades until suitable assets exist. */
internal object AssessmentPlanner {
    fun plan(ids: List<String>, choiceIds: Set<String>, history: List<Evidence>,
             preferred: Set<String>, now: Long, lastWord: String? = null): List<ReviewTask> {
        val states = ReviewPolicy.states(history)
        val candidates = ids.distinct().map { id ->
            val recognition = states[id to Skill.RECOGNITION]
            val recall = states[id to Skill.RECALL]
            val skill = if (id !in choiceIds) Skill.RECALL
                else if (recognition == null || (recognition.dueMs <= now &&
                    (recall == null || recognition.dueMs <= recall.dueMs))) Skill.RECOGNITION
                else Skill.RECALL
            ReviewTask(id, skill)
        }
        val filtered = candidates.filter { it.wordId != lastWord }.ifEmpty { candidates }
        fun state(task: ReviewTask) = states[task.wordId to task.skill]
        val due = filtered.filter { state(it)?.let { s -> s.dueMs <= now } == true }
            .sortedWith(compareBy<ReviewTask> { state(it)!!.streak }.thenBy { state(it)!!.dueMs })
        val fresh = filtered.filter { state(it) == null }
            .sortedWith(compareBy<ReviewTask> { if (it.wordId in preferred) 0 else 1 }
                .thenBy { if (it.skill == Skill.RECOGNITION) 0 else 1 })
        val later = filtered.filter { state(it)?.let { s -> s.dueMs > now } == true }
            .sortedBy { state(it)!!.dueMs }
        // Reserve room for new tasks so weak words cannot monopolize all sessions.
        val newCount = if (due.isEmpty() && later.isEmpty()) 10 else 3
        val primary = due.take(10 - minOf(newCount, fresh.size))
        return (primary + fresh.take(newCount) + due.drop(primary.size) + later).take(10)
    }
}
