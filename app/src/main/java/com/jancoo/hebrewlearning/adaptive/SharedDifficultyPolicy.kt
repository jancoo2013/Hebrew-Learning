package com.jancoo.hebrewlearning.adaptive

/** The evidence cursor is the number of immutable committed rows at the last
 * level change. It is not a wall-clock timestamp or a mastery score. */
internal data class DifficultyState(val band: Int, val since: Int) {
    init { require(band in 1..6 && since >= 0) }
}

internal object SharedDifficultyPolicy {
    fun manual(current: DifficultyState, requested: Int, historySize: Int): DifficultyState {
        val next = requested.coerceIn(1, 6)
        if (next == current.band || kotlin.math.abs(next - current.band) != 1) return current
        return DifficultyState(next, historySize)
    }

    fun evaluate(current: DifficultyState, bands: Map<String, Int>, history: List<Evidence>): DifficultyState {
        // If storage was replaced, restart the evidence window without guessing.
        if (current.since > history.size) return current.copy(since = history.size)
        val population = bands.values.count { it == current.band }
        if (population == 0) return current
        val recent = history.drop(current.since).filter {
            bands[it.wordId] == current.band &&
                it.skill == Skill.RECOGNITION && it.prompt == Prompt.TEXT_CHOICE &&
                it.outcome in setOf(Outcome.CORRECT, Outcome.INCORRECT)
        }.associateBy { it.wordId }.values
        val wrong = recent.count { it.outcome == Outcome.INCORRECT }
        val states = ReviewPolicy.states(history)
        val confirmed = recent.count {
            it.outcome == Outcome.CORRECT &&
                (states[it.wordId to Skill.RECOGNITION]?.streak ?: 0) >= 2
        }
        val upper = history.drop(current.since).filter {
            bands[it.wordId] == current.band + 1 && it.skill == Skill.RECOGNITION &&
                it.prompt == Prompt.TEXT_CHOICE && it.outcome in setOf(Outcome.CORRECT, Outcome.INCORRECT)
        }.associateBy { it.wordId }.values
        val upperPopulation = bands.values.count { it == current.band + 1 }
        val upperPassed = upperPopulation > 0 && upper.size >= minOf(5, upperPopulation) &&
            upper.count { it.outcome == Outcome.CORRECT } * 5 >= upper.size * 4
        val next = when {
            current.band > 1 && recent.size >= minOf(5, population) && wrong * 5 >= recent.size * 3 -> current.band - 1
            current.band < 6 && confirmed >= minOf(8, population) &&
                confirmed * 5 >= recent.size * 4 && upperPassed -> current.band + 1
            else -> current.band
        }
        return if (next == current.band) current else DifficultyState(next, history.size)
    }
}
