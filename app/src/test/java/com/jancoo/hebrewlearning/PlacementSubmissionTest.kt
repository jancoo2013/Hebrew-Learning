package com.jancoo.hebrewlearning

import com.jancoo.hebrewlearning.adaptive.*
import org.junit.Assert.*
import org.junit.Test

class PlacementSubmissionTest {
    @Test fun beginnerDoesNotCreateInventedEvidence() {
        val submission = PlacementSubmission.fromAnswers(0, intArrayOf(), 100)
        assertEquals(Placement.result(0, 0), submission.result)
        assertTrue(submission.evidence.isEmpty())
    }

    @Test fun recordsActualWordsAndOutcomesAcrossAllBands() {
        for (level in 1..6) {
            val questions = Placement.questions(level)
            val answers = questions.mapIndexed { i, q -> if (i < 3) q.correct else (q.correct + 1) % 3 }.toIntArray()
            val submission = PlacementSubmission.fromAnswers(level, answers, 123)
            assertEquals(Placement.result(level, 3), submission.result)
            assertEquals(questions.map { it.id }, submission.evidence.map { it.wordId })
            assertEquals(3, submission.evidence.count { it.outcome == Outcome.CORRECT })
            assertEquals(2, submission.evidence.count { it.outcome == Outcome.INCORRECT })
            assertTrue(submission.evidence.all { it.skill == Skill.RECOGNITION && it.prompt == Prompt.TEXT_CHOICE && it.hint == 0 && it.atMs == 123L })
            val states = ReviewPolicy.states(submission.evidence)
            assertEquals(5, states.size)
            assertTrue(states.keys.all { it.second == Skill.RECOGNITION })
            assertTrue(states.values.all { it.streak in 0..1 })
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsIncompleteQuiz() {
        PlacementSubmission.fromAnswers(2, intArrayOf(0, 1), 123)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnansweredItem() {
        PlacementSubmission.fromAnswers(2, intArrayOf(0, 1, -1, 0, 2), 123)
    }
}
