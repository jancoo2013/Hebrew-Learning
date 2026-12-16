package com.jancoo.hebrewlearning

import com.jancoo.hebrewlearning.adaptive.Outcome
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class PlacementQuizTest {
    private val bank = (1..20).associate { n ->
        val id = "he-" + n.toString().padStart(3, '0')
        id to PlacementQuestion(id, listOf("correct " + n, "wrong 1", "wrong 2"), 0)
    }
    private val bands = bank.keys.associateWith { if (it.removePrefix("he-").toInt() <= 4) 6 else 5 }

    @Test fun smallBandUsesNearestWordsAndNextQuizChanges() {
        val first = PlacementQuiz.pick(6, bank, bands, random = Random(123))
        assertEquals(5, first.toSet().size)
        assertEquals(4, first.count { bands[it] == 6 })
        val next = PlacementQuiz.pick(6, bank, bands, first.toSet(), Random(123))
        assertEquals(5, next.toSet().size)
        assertNotEquals(first.toSet(), next.toSet())
    }

    @Test fun restorationPreservesOptionOrderAndScoringUsesActualIds() {
        val ids = PlacementQuiz.pick(5, bank, bands, random = Random(7))
        val questions = PlacementQuiz.restore(ids, bank, 234)
        assertEquals(questions, PlacementQuiz.restore(ids, bank, 234))
        val results = questions.mapIndexed { i, q ->
            val selected = if (i < 3) q.correct else (q.correct + 1) % 3
            if (selected == q.correct) 1 else 0
        }.toIntArray()
        val submission = PlacementSubmission.fromResults(5, ids.map { it.removePrefix("he-").toInt() }.toIntArray(), results, 100)
        assertEquals(ids, submission.evidence.map { it.wordId })
        assertEquals(3, submission.evidence.count { it.outcome == Outcome.CORRECT })
    }
}
