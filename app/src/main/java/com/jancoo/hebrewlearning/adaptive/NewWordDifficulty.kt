package com.jancoo.hebrewlearning.adaptive

import kotlin.math.abs

/** Editorial difficulty is a starting prior, not a mastery grade. */
internal class NewWordDifficulty(
    private val bands: Map<String, Int>,
    private val placementBand: Int,
    private val fixedTarget: Int? = null,
) {
    private val population = bands.values.groupingBy { it }.eachCount()

    /** Only explicit recognition answers affect the difficulty estimate.
     * Spaced repetitions are counted by ReviewPolicy, not by raw tap count.
     * Speech matches, technical failures, skips and views are not knowledge errors.
     */
    fun targetBand(states: Map<Pair<String, Skill>, SkillState>, history: List<Evidence>): Int {
        val latest = history.asSequence()
            .filter { it.skill == Skill.RECOGNITION && it.prompt == Prompt.TEXT_CHOICE &&
                (it.outcome == Outcome.CORRECT || it.outcome == Outcome.INCORRECT) && it.wordId in bands }
            .sortedBy { it.atMs }.associateBy { it.wordId }
        val byBand = latest.values.groupBy { bands.getValue(it.wordId) }
        fun weak(band: Int): Boolean {
            val size = population[band] ?: return false
            val tested = byBand[band].orEmpty()
            if (tested.size < minOf(5, size)) return false
            val wrong = tested.count { it.outcome == Outcome.INCORRECT }
            return wrong * 5 >= tested.size * 3
        }
        fun strong(band: Int): Boolean {
            val size = population[band] ?: return false
            val tested = byBand[band].orEmpty()
            val confirmed = tested.count { event ->
                event.outcome == Outcome.CORRECT &&
                    (states[event.wordId to Skill.RECOGNITION]?.streak ?: 0) >= 2
            }
            return confirmed >= minOf(8, size) && confirmed * 5 >= tested.size * 4
        }
        fun upperPassed(band: Int): Boolean {
            val size = population[band] ?: return false
            val tested = byBand[band].orEmpty()
            return tested.size >= minOf(5, size) &&
                tested.count { it.outcome == Outcome.CORRECT } * 5 >= tested.size * 4
        }
        // Placement is a starting guess, never a floor. Advancing also requires
        // distinct successful probes from the actual next band.
        var target = placementBand.coerceIn(1, 6)
        while (target > 1 && weak(target)) target--
        while (target < 6 && strong(target) && upperPassed(target + 1)) target++
        return target
    }

    fun rank(ids: List<String>, states: Map<Pair<String, Skill>, SkillState>,
             limit: Int, history: List<Evidence>): List<String> {
        val target = fixedTarget?.coerceIn(1, 6) ?: targetBand(states, history)
        val ranked = ids.sortedWith(compareBy<String> { abs(bands.getValue(it) - target) }
            .thenBy { bands.getValue(it) }.thenBy { it })

        if (limit < 2 || ranked.take(limit).any { bands.getValue(it) > target }) return ranked
        val stretchIndex = ranked.indexOfFirst { bands.getValue(it) > target }
        if (stretchIndex < 0) return ranked
        return ranked.toMutableList().apply { add(limit - 1, removeAt(stretchIndex)) }
    }
}
