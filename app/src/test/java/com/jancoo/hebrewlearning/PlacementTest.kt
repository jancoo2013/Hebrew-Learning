package com.jancoo.hebrewlearning

import org.junit.Assert.*
import org.junit.Test

class PlacementTest {
    @Test fun zeroStartsAtBeginning() {
        assertEquals(0, Placement.result(0, 0).suggestedBand)
    }
    @Test fun fiveUniqueQuestionsWithThreeDistinctChoices() {
        val all = (1..6).flatMap { level ->
            val questions = Placement.questions(level)
            assertEquals(5, questions.size)
            assertEquals(setOf(0, 1, 2), questions.map { it.correct }.toSet())
            questions.forEach { question ->
                assertEquals(3, question.options.distinct().size)
                assertTrue(question.correct in 0..2)
            }
            questions
        }
        assertEquals(30, all.map { it.id }.distinct().size)
    }
    @Test fun scoreChangesBandOnlyOneStep() {
        for (level in 1..6) for (score in 0..5) {
            val expected = when (score) {
                0, 1 -> maxOf(1, level - 1)
                4, 5 -> minOf(6, level + 1)
                else -> level
            }
            assertEquals(expected, Placement.result(level, score).suggestedBand)
        }
    }
}
