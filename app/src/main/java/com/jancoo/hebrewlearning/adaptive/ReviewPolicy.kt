package com.jancoo.hebrewlearning.adaptive

/** HEB-06A: evidence is skill-specific. No audio or speech transcript is retained. */
internal enum class Skill { RECOGNITION, RECALL, CONTEXT, PRONUNCIATION }
internal enum class Prompt { TEXT_CHOICE, REVERSE_CHOICE, RUSSIAN_TO_HEBREW, IMAGE_TO_HEBREW, LISTENING, CONTEXT, PRONUNCIATION }
internal enum class Outcome { CORRECT, INCORRECT, HINTED, REVEALED, SKIPPED, SELF_REPORT, ASR_MATCH, TECHNICAL_RETRY }
internal data class Evidence(
    val wordId: String, val skill: Skill, val prompt: Prompt,
    val atMs: Long, val outcome: Outcome, val hint: Int = 0
) {
    init {
        require(wordId.matches(Regex("he-[0-9]{3}")))
        require(atMs >= 0 && hint in 0..2)
        require(outcome != Outcome.CORRECT || hint == 0)
        require(outcome != Outcome.HINTED || hint == 1)
        require(outcome != Outcome.REVEALED || hint == 2)
        require(outcome != Outcome.ASR_MATCH || skill == Skill.RECALL)
        require(prompt !in setOf(Prompt.TEXT_CHOICE, Prompt.REVERSE_CHOICE) || skill == Skill.RECOGNITION)
    }
}
internal data class SkillState(
    val streak: Int = 0, val dueMs: Long = 0, val lastMs: Long = 0,
    val observed: Boolean = false
)
internal object ReviewPolicy {
    const val HOUR = 3_600_000L
    const val DAY = 24 * HOUR
    private val intervals = listOf(10 * 60_000L, DAY, 3 * DAY, 7 * DAY, 14 * DAY, 30 * DAY)

    // Conservative initial policy, deliberately tunable after device sessions.
    fun apply(previous: SkillState, event: Evidence): SkillState {
        if (event.outcome == Outcome.TECHNICAL_RETRY) return previous
        if (previous.observed && event.atMs < previous.lastMs) return previous
        val independent = event.outcome == Outcome.CORRECT && event.hint == 0
        // Early practice is useful, but cannot accelerate spaced mastery.
        if (independent && previous.observed && previous.streak > 0 && event.atMs < previous.dueMs) return previous
        val streak = when {
            independent -> (previous.streak + 1).coerceAtMost(intervals.size)
            event.outcome in setOf(Outcome.INCORRECT, Outcome.HINTED, Outcome.REVEALED) -> 0
            else -> previous.streak
        }
        val delay = when {
            independent -> intervals[streak - 1]
            event.outcome in setOf(Outcome.INCORRECT, Outcome.HINTED, Outcome.REVEALED) -> intervals[0]
            event.outcome == Outcome.SKIPPED -> HOUR
            else -> DAY
        }
        val due = event.atMs + delay.coerceAtMost(Long.MAX_VALUE - event.atMs)
        return SkillState(streak, if (event.outcome in setOf(Outcome.ASR_MATCH, Outcome.SELF_REPORT, Outcome.SKIPPED) && previous.observed) minOf(previous.dueMs, due) else due, event.atMs, true)
    }

    fun states(history: List<Evidence>): Map<Pair<String, Skill>, SkillState> {
        val result = mutableMapOf<Pair<String, Skill>, SkillState>()
        history.sortedBy { it.atMs }.forEach { event ->
            if (event.outcome != Outcome.TECHNICAL_RETRY) {
                val key = event.wordId to event.skill
                result[key] = apply(result[key] ?: SkillState(), event)
            }
        }
        return result
    }

    /** A session has at most ten distinct words and at most three unseen words
     * when review evidence exists. A new learner can start with ten unseen words.
     * preferredIds are a provisional placement prior, not proof of mastery. */
    fun select(
        eligibleIds: List<String>, history: List<Evidence>, skill: Skill, nowMs: Long,
        preferredIds: Set<String> = emptySet(), limit: Int = 10,
        avoidId: String? = null
    ): List<String> {
        require(limit in 1..10 && nowMs >= 0)
        val states = states(history)
        val ids = eligibleIds.distinct().filter { it != avoidId }
        val seen = ids.filter { states[it to skill]?.observed == true }
        val unseen = ids.filterNot { it in seen }.sortedBy { if (it in preferredIds) 0 else 1 }
        val due = seen.filter { states.getValue(it to skill).dueMs <= nowMs }
            .sortedWith(compareBy<String> { states.getValue(it to skill).streak }
                .thenBy { states.getValue(it to skill).dueMs })
        val later = seen.filterNot { it in due }
            .sortedBy { states.getValue(it to skill).dueMs }
        val newBudget = if (seen.isEmpty()) limit else minOf(3, limit)
        val result = (due + unseen.take(newBudget) + later).take(limit).toMutableList()
        if (result.isEmpty() && avoidId in eligibleIds) result.add(requireNotNull(avoidId))
        return result
    }
}

/** Versioned, delimiter-safe local history. Unknown/corrupt records fail closed. */
internal object EvidenceCodec {
    fun encode(event: Evidence): String = listOf("1", event.wordId, event.skill.name,
        event.prompt.name, event.atMs.toString(), event.outcome.name, event.hint.toString()).joinToString("|")

    fun decode(line: String): Evidence? = try {
        val parts = line.split('|')
        require(parts.size == 7 && parts[0] == "1")
        Evidence(parts[1], Skill.valueOf(parts[2]), Prompt.valueOf(parts[3]),
            parts[4].toLong(), Outcome.valueOf(parts[5]), parts[6].toInt())
    } catch (_: IllegalArgumentException) { null }
}
