package com.jancoo.hebrewlearning.adaptive

import org.junit.Assert.*
import org.junit.Test

class ReviewPolicyTest {
    private val id = "he-001"
    private fun e(outcome: Outcome, at: Long = 1000L, hint: Int = 0) =
        Evidence(id, Skill.RECOGNITION, Prompt.TEXT_CHOICE, at, outcome, hint)

    @Test fun independentSuccessIncreasesInterval() {
        val first = ReviewPolicy.apply(SkillState(), e(Outcome.CORRECT))
        val second = ReviewPolicy.apply(first, e(Outcome.CORRECT, first.dueMs))
        assertEquals(1, first.streak)
        assertEquals(2, second.streak)
        assertEquals(ReviewPolicy.DAY, second.dueMs - first.dueMs)
    }
    @Test fun earlyRepeatedSuccessDoesNotInflateMastery() {
        val first = ReviewPolicy.apply(SkillState(), e(Outcome.CORRECT))
        assertEquals(first, ReviewPolicy.apply(first, e(Outcome.CORRECT, first.lastMs + 1)))
    }
    @Test fun hintAndErrorDoNotAdvanceMastery() {
        val old = SkillState(4, 10000000L, 500L, true)
        for (event in listOf(e(Outcome.INCORRECT), e(Outcome.HINTED, hint = 1), e(Outcome.REVEALED, hint = 2))) {
            val next = ReviewPolicy.apply(old, event)
            assertEquals(0, next.streak)
            assertTrue(next.dueMs < old.dueMs)
        }
    }
    @Test fun retryDoesNotChangeProgress() {
        val old = SkillState(2, 100000L, 500L, true)
        assertEquals(old, ReviewPolicy.apply(old, e(Outcome.TECHNICAL_RETRY)))
        assertTrue(ReviewPolicy.states(listOf(e(Outcome.TECHNICAL_RETRY))).isEmpty())
    }
    @Test fun recognitionIsNotRecall() {
        val history = listOf(e(Outcome.CORRECT))
        assertFalse(ReviewPolicy.states(history).containsKey(id to Skill.RECALL))
    }
    @Test fun unvalidatedAsrMatchDoesNotAdvanceRecall() {
        val event = Evidence(id, Skill.RECALL, Prompt.RUSSIAN_TO_HEBREW, 1000, Outcome.ASR_MATCH)
        assertEquals(0, ReviewPolicy.apply(SkillState(), event).streak)
    }
    @Test fun selfReportAndSkipDoNotAdvanceOrDelayExistingDueDate() {
        val old = SkillState(2, 900L, 500L, true)
        for (outcome in listOf(Outcome.SELF_REPORT, Outcome.SKIPPED)) {
            val next = ReviewPolicy.apply(old, e(outcome))
            assertEquals(old.streak, next.streak)
            assertEquals(old.dueMs, next.dueMs)
        }
    }
    @Test fun dueBeforeNewAndNoDuplicateOrImmediateRepeat() {
        val ids = (1..15).map { "he-" + it.toString().padStart(3, '0') }
        val history = listOf(e(Outcome.INCORRECT))
        val selected = ReviewPolicy.select(ids + id, history, Skill.RECOGNITION, ReviewPolicy.DAY, avoidId = "he-002")
        assertEquals(id, selected.first())
        assertEquals(4, selected.size)
        assertEquals(selected.distinct(), selected)
        assertFalse("he-002" in selected)
    }
    @Test fun newLearnerGetsTenWordsWithPlacementPrior() {
        val ids = (1..20).map { "he-" + it.toString().padStart(3, '0') }
        val result = ReviewPolicy.select(ids, emptyList(), Skill.RECOGNITION, 0, setOf("he-020"))
        assertEquals(10, result.size)
        assertEquals("he-020", result.first())
    }
    @Test fun localHistoryRoundTripAndRejectMalformed() {
        val event = e(Outcome.REVEALED, hint = 2)
        assertEquals(event, EvidenceCodec.decode(EvidenceCodec.encode(event)))
        assertNull(EvidenceCodec.decode("2|he-001|RECOGNITION|TEXT_CHOICE|0|CORRECT|0"))
        assertNull(EvidenceCodec.decode("1|he-001|RECOGNITION|TEXT_CHOICE|0|CORRECT|2"))
    }
}
