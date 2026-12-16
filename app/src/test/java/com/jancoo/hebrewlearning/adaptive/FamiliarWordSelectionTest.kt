package com.jancoo.hebrewlearning.adaptive

import org.junit.Assert.*
import org.junit.Test

class FamiliarWordSelectionTest {
    private val ids = (1..20).map { "he-" + it.toString().padStart(3, '0') }
    private val second = 600_001L
    private val now = second + 1
    private fun correct(id: String, at: Long) =
        Evidence(id, Skill.RECOGNITION, Prompt.TEXT_CHOICE, at, Outcome.CORRECT)
    private fun familiar(id: String) = listOf(correct(id, 1), correct(id, second))

    @Test fun confirmedRecognitionDefersPassiveCardsWhileNewWordsRemain() {
        val history = ids.take(10).flatMap(::familiar)
        val plan = StudyPlanner.plan(ids, history, emptyMap(), emptySet(), now)
        assertEquals(ids.drop(10).toSet(), plan.toSet())
        assertTrue(ReviewPolicy.states(history).keys.none { it.second == Skill.RECALL })
    }

    @Test fun dueOrExplicitlyWeakFamiliarWordsRemainInStudy() {
        val id = ids.first()
        val history = familiar(id)
        assertTrue(id in StudyPlanner.plan(ids, history, emptyMap(), emptySet(), second + ReviewPolicy.DAY))
        val wrong = Evidence(id, Skill.RECALL, Prompt.RUSSIAN_TO_HEBREW, now, Outcome.REVEALED, 2)
        val retry = Evidence(id, Skill.RECALL, Prompt.RUSSIAN_TO_HEBREW, now, Outcome.TECHNICAL_RETRY)
        assertEquals(id, StudyPlanner.plan(ids, history + wrong, emptyMap(), emptySet(), now).first())
        assertFalse(id in StudyPlanner.plan(ids, history + retry, emptyMap(), emptySet(), now))
    }

    @Test fun knownWordsAreNotPermanentlyExcluded() {
        val history = ids.take(3).flatMap(::familiar)
        val plan = StudyPlanner.plan(ids.take(3), history, emptyMap(), emptySet(), now)
        assertEquals(ids.take(3).toSet(), plan.toSet())
    }

    @Test fun newRecognitionAndRecallArePreferredToEarlyRepeatedSkills() {
        val history = ids.take(10).flatMap { id ->
            familiar(id) + Evidence(id, Skill.RECALL, Prompt.RUSSIAN_TO_HEBREW, second, Outcome.ASR_MATCH)
        }
        val tasks = AssessmentPlanner.plan(ids, ids.toSet(), history, emptySet(), now)
        assertEquals(ids.drop(10).toSet(), tasks.map { it.wordId }.toSet())
        assertTrue(tasks.count { it.skill == Skill.RECOGNITION } >= 3)
        assertTrue(tasks.count { it.skill == Skill.RECALL } >= 3)
        assertTrue(ReviewPolicy.states(history).filterKeys { it.second == Skill.RECALL }.values.all { it.streak == 0 })
    }
}
