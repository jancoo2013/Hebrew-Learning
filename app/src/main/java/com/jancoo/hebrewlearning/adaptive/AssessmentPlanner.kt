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
             preferred: Set<String>, now: Long, lastWord: String? = null,
             difficulty: NewWordDifficulty? = null, recallIds: Set<String> = ids.toSet(), storyFocus: Set<String> = emptySet()): List<ReviewTask> {
        val states = ReviewPolicy.states(history)
        val candidates = ids.distinct().filter { it in choiceIds || it in recallIds }.map { id ->
            val recognition = states[id to Skill.RECOGNITION]
            val recall = states[id to Skill.RECALL]
            val skill = when {
                id in storyFocus && id in choiceIds -> Skill.RECOGNITION
                id !in recallIds -> Skill.RECOGNITION
                id !in choiceIds -> Skill.RECALL
                recall != null && recall.dueMs <= now && (recognition == null ||
                    recognition.dueMs > now || recall.streak < recognition.streak ||
                    (recall.streak == recognition.streak && recall.dueMs < recognition.dueMs)) -> Skill.RECALL
                recognition == null || recognition.dueMs <= now -> Skill.RECOGNITION
                else -> Skill.RECALL
            }
            ReviewTask(id, skill)
        }
        val filtered = candidates.filter { it.wordId != lastWord }.ifEmpty { candidates }
        fun state(task: ReviewTask) = states[task.wordId to task.skill]
        val due = filtered.filter { state(it)?.let { s -> s.dueMs <= now } == true }
            .sortedWith(compareBy<ReviewTask> { state(it)!!.streak }.thenBy { state(it)!!.dueMs })
        val untested = filtered.filter { state(it) == null }
        val later = filtered.filter { state(it)?.let { s -> s.dueMs > now } == true }
            .sortedBy { state(it)!!.dueMs }
        // Reserve room for new tasks so weak words cannot monopolize all sessions.
        val newCount = if (due.isEmpty() && later.isEmpty()) 10 else 3
        val fresh = if (difficulty == null) {
            untested.sortedWith(compareBy<ReviewTask> { if (it.wordId in preferred) 0 else 1 }
                .thenBy { if (it.skill == Skill.RECOGNITION) 0 else 1 })
        } else {
            val (known, unseen) = untested.partition {
                val other = if (it.skill == Skill.RECOGNITION) Skill.RECALL else Skill.RECOGNITION
                states.containsKey(it.wordId to other)
            }
            val unseenById = unseen.associateBy { it.wordId }
            val knownSlots = if (known.isEmpty()) 0 else 1
            known.take(knownSlots) +
                difficulty.rank(unseenById.keys.toList(), states, newCount - knownSlots, history).map(unseenById::getValue) +
                known.drop(knownSlots)
        }
        val priorityFresh = StoryPolicy.promote(fresh, storyFocus, 2) { it.wordId }
        val usedFocus = priorityFresh.take(newCount).count { it.wordId in storyFocus }
        val priorityDue = StoryPolicy.promote(due, storyFocus, (2 - usedFocus).coerceAtLeast(0)) { it.wordId }
        val primary = priorityDue.take(10 - minOf(newCount, priorityFresh.size))
        // When due reviews and the reserved new slots do not fill the session,
        // discover untested knowledge before repeating already-confirmed skills early.
        val ranked = primary + priorityFresh.take(newCount) + priorityDue.drop(primary.size) + priorityFresh.drop(newCount) + later
        val selected = ranked.take(10).toMutableList()
        // Mix modes using the chosen words where possible. Preserve the first
        // task and use non-due slots before changing lower-priority due slots.
        for (skill in listOf(Skill.RECALL, Skill.RECOGNITION)) {
            val eligibleCount = if (skill == Skill.RECALL) ranked.count { it.wordId in recallIds }
                else ranked.count { it.wordId in choiceIds }
            val minimum = minOf(3, eligibleCount, selected.size / 2)
            while (selected.count { it.skill == skill } < minimum) {
                val replaceable = (selected.lastIndex downTo 1).filter { selected[it].skill != skill }
                val sameWord = replaceable.filter { next ->
                    if (skill == Skill.RECALL) selected[next].wordId in recallIds else selected[next].wordId in choiceIds
                }
                // A candidate's initial skill is a preference, not its only valid mode.
                // When the chosen band contains mostly recognition-only words, the
                // next eligible fresh word may still be ranked as recognition.
                // Prefer existing tasks of the requested mode, then explicitly
                // convert an unused eligible word. Never convert an ambiguous prompt.
                val unused = ranked.filter { candidate ->
                    selected.none { it.wordId == candidate.wordId }
                }
                val alternative = unused.firstOrNull { it.skill == skill }
                    ?: unused.firstOrNull { candidate ->
                        candidate !in due && if (skill == Skill.RECALL)
                            candidate.wordId in recallIds else candidate.wordId in choiceIds
                    }?.copy(skill = skill)
                    ?: unused.firstOrNull { candidate ->
                        if (skill == Skill.RECALL) candidate.wordId in recallIds
                        else candidate.wordId in choiceIds
                    }?.copy(skill = skill)
                val convert = sameWord.firstOrNull { selected[it] !in due }
                val swap = replaceable.firstOrNull { selected[it] !in due }
                when {
                    convert != null -> selected[convert] = selected[convert].copy(skill = skill)
                    swap != null && alternative != null -> selected[swap] = alternative
                    alternative != null && replaceable.isNotEmpty() -> selected[replaceable.first()] = alternative
                    sameWord.isNotEmpty() -> {
                        val i = sameWord.first()
                        selected[i] = selected[i].copy(skill = skill)
                    }
                    else -> break
                }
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
