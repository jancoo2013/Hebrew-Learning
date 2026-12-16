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
        val ranked = primary + fresh.take(newCount) + due.drop(primary.size) + later + fresh.drop(newCount)
        val selected = ranked.take(10).toMutableList()
        // Guarantee exposure to both supported modes if available, without duplicating words.
        for (skill in listOf(Skill.RECALL, Skill.RECOGNITION)) {
            val minimum = minOf(3, ranked.count { it.skill == skill }, selected.size / 2)
            while (selected.count { it.skill == skill } < minimum) {
                val alternative = ranked.firstOrNull { it.skill == skill && selected.none { s -> s.wordId == it.wordId } }
                val replace = selected.indexOfLast { it.skill != skill }
                if (replace < 0) break
                if (alternative != null) selected[replace] = alternative
                else break
            }
        }
        // When every word has a translation question, fresh candidates normally
        // prefer recognition. Reserve some spoken recall slots even in that case.
        // Never change the first task or duplicate a word.
        for (skill in listOf(Skill.RECALL, Skill.RECOGNITION)) {
            val eligibleCount = if (skill == Skill.RECALL) selected.size
                else selected.count { it.wordId in choiceIds }
            val minimum = minOf(3, eligibleCount, selected.size / 2)
            while (selected.count { it.skill == skill } < minimum) {
                val replace = (selected.lastIndex downTo 1).firstOrNull { i ->
                    selected[i].skill != skill && (skill == Skill.RECALL || selected[i].wordId in choiceIds)
                } ?: break
                selected[replace] = selected[replace].copy(skill = skill)
            }
        }
        // Keep the highest priority first; distribute the other mode throughout the session.
        if (selected.isEmpty()) return emptyList()
        val mixed = mutableListOf(selected.removeAt(0))
        while (selected.isNotEmpty()) {
            val other = selected.indexOfFirst { it.skill != mixed.last().skill }
            mixed.add(selected.removeAt(if (other >= 0) other else 0))
        }
        return mixed
    }
}
