package com.jancoo.hebrewlearning.adaptive

import org.junit.Assert.*
import org.junit.Test

class ProgressOverviewTest {
    private val ids = setOf("he-001", "he-002", "he-003", "he-004")
    private fun recognition(id: String, time: Long, outcome: Outcome) =
        Evidence(id, Skill.RECOGNITION, Prompt.TEXT_CHOICE, time, outcome)

    @Test fun separatesViewedTestedConfirmedAndSpoken() {
        val history = listOf(
            recognition("he-001", 1, Outcome.CORRECT),
            recognition("he-001", 2, Outcome.CORRECT),
            recognition("he-002", 1, Outcome.CORRECT),
            recognition("he-002", 600_001, Outcome.CORRECT),
            Evidence("he-003", Skill.RECALL, Prompt.RUSSIAN_TO_HEBREW, 1, Outcome.ASR_MATCH),
            Evidence("he-004", Skill.RECALL, Prompt.RUSSIAN_TO_HEBREW, 1, Outcome.TECHNICAL_RETRY),
            recognition("he-300", 1, Outcome.CORRECT)
        )
        val result = ProgressOverview.from(ids, setOf("he-004", "he-300"), history)
        assertEquals(setOf("he-004"), result.viewed)
        assertEquals(setOf("he-001", "he-002"), result.tested)
        assertEquals(setOf("he-002"), result.confirmed)
        assertEquals(setOf("he-003"), result.spokenMatches)
        assertEquals(setOf("he-002", "he-004"), result.learnedWords)
        assertEquals(6, result.answers)
    }

    @Test fun laterWrongAnswerRemovesConfirmedRecognition() {
        val events = listOf(recognition("he-001", 1, Outcome.CORRECT),
            recognition("he-001", 600_001, Outcome.CORRECT),
            recognition("he-001", 600_002, Outcome.INCORRECT))
        val result = ProgressOverview.from(ids, emptySet(), events)
        assertTrue(result.confirmed.isEmpty())
        assertEquals(setOf("he-001"), result.learnedWords)
        assertEquals(setOf("he-001"), result.tested)
    }
}
