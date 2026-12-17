package com.jancoo.hebrewlearning.adaptive

internal enum class LearningMilestone { UNSEEN, EXPOSED, RECOGNIZED, REPRODUCED, CONSOLIDATED }
internal enum class LessonMode { INTRO, FORWARD, REVERSE, RECALL }

internal data class LessonStep(val wordId: String, val mode: LessonMode) {
    val key: String get() = wordId + ":" + mode.name
    companion object {
        fun fromKey(key: String): LessonStep {
            val parts = key.split(':')
            require(parts.size == 2)
            return LessonStep(parts[0], LessonMode.valueOf(parts[1]))
        }
    }
}

/** Attained milestones are historical, while current strength and review deadlines are independent. */
internal object PersonalLessonPlanner {
    fun milestones(ids: Set<String>, viewed: Set<String>, history: List<Evidence>): Map<String, LearningMilestone> {
        val reached = ids.associateWith { if (it in viewed) LearningMilestone.EXPOSED else LearningMilestone.UNSEEN }.toMutableMap()
        val states = mutableMapOf<String, SkillState>()
        fun advance(id: String, next: LearningMilestone) {
            if (next.ordinal > reached.getValue(id).ordinal) reached[id] = next
        }
        history.sortedBy { it.atMs }.filter { it.wordId in ids }.forEach { e ->
            if (e.outcome != Outcome.TECHNICAL_RETRY) advance(e.wordId, LearningMilestone.EXPOSED)
            if (e.skill == Skill.RECOGNITION) {
                val state = ReviewPolicy.apply(states[e.wordId] ?: SkillState(), e)
                states[e.wordId] = state
                if (state.streak >= 1) advance(e.wordId, LearningMilestone.RECOGNIZED)
                if (state.streak >= 2) advance(e.wordId, LearningMilestone.CONSOLIDATED)
            }
            // A match is evidence of recall, not a pronunciation score.
            if (e.skill == Skill.RECALL && e.outcome in setOf(Outcome.CORRECT, Outcome.ASR_MATCH))
                advance(e.wordId, LearningMilestone.REPRODUCED)
        }
        return reached
    }

    fun newBudget(history: List<Evidence>): Int {
        val latest = history.asSequence().filter { it.skill == Skill.RECOGNITION &&
            it.outcome in setOf(Outcome.CORRECT, Outcome.INCORRECT, Outcome.HINTED, Outcome.REVEALED) }
            .sortedByDescending { it.atMs }.distinctBy { it.wordId }.take(20).toList()
        if (latest.size < 10) return 3
        val correct = latest.count { it.outcome == Outcome.CORRECT } * 100 / latest.size
        return when {
            correct < 40 -> 1
            correct < 65 -> 2
            correct < 85 -> 3
            correct < 95 -> 4
            else -> 5
        }
    }

    fun plan(ids: List<String>, choiceIds: Set<String>, reverseIds: Set<String>, recallIds: Set<String>,
             history: List<Evidence>, viewed: Set<String>, now: Long, difficulty: NewWordDifficulty?,
             focus: Set<String> = emptySet()): List<LessonStep> {
        val eligible = ids.distinct().filter { it in choiceIds }
        if (eligible.isEmpty()) return emptyList()
        val states = ReviewPolicy.states(history)
        val attained = milestones(eligible.toSet(), viewed, history)
        val fresh = eligible.filter { attained[it] == LearningMilestone.UNSEEN }
        val known = eligible.filterNot { it in fresh }
        fun state(id: String) = states[id to Skill.RECOGNITION]
        val review = known.filter { state(it) == null || state(it)!!.dueMs <= now }
            .sortedWith(compareBy<String> { state(it)?.streak ?: 0 }.thenBy { state(it)?.dueMs ?: 0L }.thenBy { it })
        val later = known.filterNot { it in review }.sortedBy { state(it)?.dueMs ?: Long.MAX_VALUE }
        // Keep the mix across categories; difficult story words may use one reserved slot.
        val budget = newBudget(history)
        val rankedFresh = difficulty?.rank(fresh, states, budget, history) ?: fresh
        val selectedNew = if (budget == 1 && history.count { it.skill == Skill.RECOGNITION } % 3 == 0)
            (rankedFresh.firstOrNull { it in focus } ?: rankedFresh.firstOrNull())?.let { listOf(it) }.orEmpty()
            else StoryPolicy.promote(rankedFresh, focus, 1) { it }.take(budget)
        val selectedReview = StoryPolicy.promote(review, focus, 2) { it }.take(10 - selectedNew.size)
        // Prefer due words. Early practice only if there is nothing new or due.
        val selectedOld = if (selectedNew.isEmpty() && selectedReview.isEmpty()) later.take(5) else selectedReview
        val first = mutableListOf<LessonStep>()
        val second = mutableListOf<LessonStep>()
        val third = mutableListOf<LessonStep>()
        val max = maxOf(selectedNew.size, selectedOld.size)
        for (i in 0 until max) {
            selectedOld.getOrNull(i)?.let { id ->
                first += LessonStep(id, LessonMode.FORWARD)
                if (id in reverseIds && i < 3) second += LessonStep(id, LessonMode.REVERSE)
                if (id in recallIds && i < 2) third += LessonStep(id, LessonMode.RECALL)
            }
            selectedNew.getOrNull(i)?.let { id ->
                first += LessonStep(id, LessonMode.INTRO)
                second += LessonStep(id, LessonMode.FORWARD)
                if (id in reverseIds) third += LessonStep(id, LessonMode.REVERSE)
                else if (id in recallIds) third += LessonStep(id, LessonMode.RECALL)
            }
        }
        // All introductions precede later exercises; no identical exercise twice.
        // Avoid a consecutive word where an alternative is available.
        val result = mutableListOf<LessonStep>()
        for (pass in listOf(first, second, third)) {
            val remaining = pass.toMutableList()
            while (remaining.isNotEmpty()) {
                val next = remaining.indexOfFirst { it.wordId != result.lastOrNull()?.wordId }
                result += remaining.removeAt(if (next >= 0) next else 0)
            }
        }
        return result
    }
}
