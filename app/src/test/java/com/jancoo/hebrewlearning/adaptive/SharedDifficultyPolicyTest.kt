package com.jancoo.hebrewlearning.adaptive

import org.junit.Assert.*
import org.junit.Test

class SharedDifficultyPolicyTest {
    private val ids = (1..12).map { "he-" + it.toString().padStart(3, '0') }
    private val bands = ids.associateWith { 3 }
    private fun event(id: String, at: Long, outcome: Outcome) =
        Evidence(id, Skill.RECOGNITION, Prompt.TEXT_CHOICE, at, outcome)

    @Test fun historicalFailuresCannotUndoManualChange() {
        val old = ids.take(6).map { event(it, 1, Outcome.INCORRECT) }
        val manual = SharedDifficultyPolicy.manual(DifficultyState(2, 0), 3, old.size)
        assertEquals(DifficultyState(3, 6), manual)
        assertEquals(manual, SharedDifficultyPolicy.evaluate(manual, bands, old))
        val fresh = ids.take(5).map { event(it, 2, Outcome.INCORRECT) }
        assertEquals(DifficultyState(2, 11), SharedDifficultyPolicy.evaluate(manual, bands, old + fresh))
    }

    @Test fun spacedSuccessesPromoteOnlyWithNewRelevantEvidence() {
        val old = ids.take(8).map { event(it, 1, Outcome.CORRECT) }
        val fresh = ids.take(8).map { event(it, 600001, Outcome.CORRECT) }
        val current = DifficultyState(3, old.size)
        assertEquals(current, SharedDifficultyPolicy.evaluate(current, bands, old + fresh.take(3)))
        val upperIds = (13..17).map { "he-" + it.toString().padStart(3, '0') }
        val expanded = bands + upperIds.associateWith { 4 }
        assertEquals(current, SharedDifficultyPolicy.evaluate(current, expanded, old + fresh))
        val probes = upperIds.mapIndexed { index, id ->
            event(id, 600002, if (index < 4) Outcome.CORRECT else Outcome.INCORRECT)
        }
        assertEquals(current, SharedDifficultyPolicy.evaluate(current, expanded, old + fresh + probes.take(4)))
        val promoted = SharedDifficultyPolicy.evaluate(current, expanded, old + fresh + probes)
        assertEquals(DifficultyState(4, 21), promoted)
        assertEquals(promoted, SharedDifficultyPolicy.evaluate(promoted, expanded, old + fresh + probes))
    }

    @Test fun boundsAndSingleSteps() {
        assertEquals(DifficultyState(1, 4), SharedDifficultyPolicy.manual(DifficultyState(1, 4), 0, 5))
        assertEquals(DifficultyState(6, 4), SharedDifficultyPolicy.manual(DifficultyState(6, 4), 7, 5))
        assertEquals(DifficultyState(3, 4), SharedDifficultyPolicy.manual(DifficultyState(3, 4), 6, 5))
    }

    @Test fun technicalFailuresAndSpeechMatchesDoNotMoveBand() {
        val history = ids.map { Evidence(it, Skill.RECALL, Prompt.RUSSIAN_TO_HEBREW, 1, Outcome.TECHNICAL_RETRY) } +
            ids.map { Evidence(it, Skill.RECALL, Prompt.RUSSIAN_TO_HEBREW, 2, Outcome.ASR_MATCH) }
        val current = DifficultyState(3, 0)
        assertEquals(current, SharedDifficultyPolicy.evaluate(current, bands, history))
    }

    @Test fun fixedTargetRanksNewWordsWithoutHistoricalReversal() {
        val all = ids + listOf("he-020", "he-021")
        val map = bands + mapOf("he-020" to 2, "he-021" to 4)
        val history = ids.take(6).map { event(it, 1, Outcome.INCORRECT) }
        val states = ReviewPolicy.states(history)
        val ranked = NewWordDifficulty(map, 3, fixedTarget = 3).rank(all, states, 1, history)
        assertEquals(3, map[ranked.first()])
        val shifted = NewWordDifficulty(map, 3, fixedTarget = 4).rank(all, states, 1, history)
        assertEquals("he-021", shifted.first())
    }

    @Test fun smallBandAndHistoryReplacement() {
        val tiny = ids.take(4).associateWith { 3 }
        val history = ids.take(4).map { event(it, 1, Outcome.INCORRECT) }
        assertEquals(DifficultyState(2, 4), SharedDifficultyPolicy.evaluate(DifficultyState(3, 0), tiny, history))
        assertEquals(DifficultyState(3, 4), SharedDifficultyPolicy.evaluate(DifficultyState(3, 100), tiny, history))
    }
}
