package com.jancoo.hebrewlearning.adaptive

import com.jancoo.hebrewlearning.Placement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VocabularyDifficultyTest {
    private val ids = (1..60).map { "he-" + it.toString().padStart(3, '0') }
    private val bands = ids.withIndex().associate { (i, id) -> id to (i / 10 + 1) }
    private val now = ReviewPolicy.DAY

    @Test
    fun placementChangesNewWordSelectionInBothPlannersRegardlessOfInputOrder() {
        val beginner = Placement.result(0, 0).suggestedBand
        val advanced = Placement.result(3, 5).suggestedBand
        for (plan in plans(advanced, order = ids.reversed())) {
            assertEquals(4, bands[plan.first()])
            assertEquals(9, plan.count { bands[it] == 4 })
            assertEquals(1, plan.count { bands[it] == 5 })
        }
        for (plan in plans(beginner)) {
            assertEquals(1, bands[plan.first()])
            assertEquals(9, plan.count { bands[it] == 1 })
        }
        assertEquals(plans(advanced), plans(advanced, order = ids.reversed()))
    }

    @Test
    fun dueWeakWordsFromEitherEndStayAheadOfNewWords() {
        val first = requireNotNull(EvidenceCodec.decode("1|he-001|RECALL|RUSSIAN_TO_HEBREW|10|REVEALED|2"))
        val last = requireNotNull(EvidenceCodec.decode("1|he-060|RECALL|RUSSIAN_TO_HEBREW|20|INCORRECT|0"))
        val overdue = Evidence(ids[10], Skill.RECOGNITION, Prompt.TEXT_CHOICE, 30, Outcome.CORRECT)
        val history = listOf(first, last, overdue)
        for (plan in plans(4, history)) {
            assertEquals(first.wordId, plan.first())
            assertTrue(last.wordId in plan)
            assertTrue(overdue.wordId in plan)
        }
        val tasks = AssessmentPlanner.plan(ids, ids.toSet(), history, emptySet(), now,
            difficulty = NewWordDifficulty(bands, 4))
        assertTrue(ReviewTask(first.wordId, Skill.RECALL) in tasks)
        assertTrue(ReviewTask(last.wordId, Skill.RECALL) in tasks)
        assertTrue(ReviewTask(overdue.wordId, Skill.RECOGNITION) in tasks)
    }

    private fun correct(id: String, at: Long) =
        Evidence(id, Skill.RECOGNITION, Prompt.TEXT_CHOICE, at, Outcome.CORRECT)

    private fun repeated(ids: List<String>) = ids.flatMap { id ->
        listOf(correct(id, 1), correct(id, 1 + 10 * 60_000L))
    }

    private fun target(placement: Int, history: List<Evidence>) =
        NewWordDifficulty(bands, placement).targetBand(ReviewPolicy.states(history), history)

    @Test
    fun threeGuessesOrEarlyRepetitionDoNotRaiseDifficulty() {
        assertEquals(1, target(1, ids.take(3).map { correct(it, 1) }))
        val early = ids.take(8).flatMap { listOf(correct(it, 1), correct(it, 2)) }
        assertEquals(1, target(1, early))
        assertEquals(1, target(1, repeated(ids.take(7))))
    }

    @Test
    fun spacedEvidenceRaisesOnlyAdjacentBandAndBandSixRemainsReachable() {
        val bandFive = ids.filter { bands[it] == 5 }.take(8)
        val history = repeated(bandFive)
        fun probe(band: Int) = ids.filter { bands[it] == band }.take(5).map { correct(it, now) }
        val four = repeated(ids.filter { bands[it] == 4 }.take(8))
        assertEquals(4, target(4, four))
        assertEquals(5, target(4, four + probe(5)))
        assertEquals(5, target(5, history))
        assertEquals(6, target(5, history + probe(6)))
        assertEquals(1, target(1, history))
        assertEquals(1, target(1, repeated(ids.take(8))))
        assertEquals(2, target(1, repeated(ids.take(8)) + probe(2)))
        for (plan in plans(1, order = ids.takeLast(10))) {
            assertTrue(plan.isNotEmpty() && plan.all { bands[it] == 6 })
        }
    }

    @Test
    fun overestimatedPlacementCanFallAndDoesNotBounceBack() {
        val wrong = ids.filter { bands[it] == 4 }.take(3).map {
            Evidence(it, Skill.RECOGNITION, Prompt.TEXT_CHOICE, now, Outcome.INCORRECT)
        }
        val passed = ids.filter { bands[it] == 4 }.drop(3).take(2).map { correct(it, now) }
        val weak = wrong + passed
        assertEquals(4, target(4, wrong)) // not enough distinct observations
        assertEquals(3, target(4, weak))
        assertEquals(3, target(4, weak + repeated(ids.filter { bands[it] == 3 }.take(8))))
        val retries = ids.filter { bands[it] == 4 }.take(5).map {
            Evidence(it, Skill.RECALL, Prompt.RUSSIAN_TO_HEBREW, now, Outcome.TECHNICAL_RETRY)
        }
        assertEquals(4, target(4, retries))
        for (plan in plans(4, weak)) {
            assertTrue(plan.any { bands[it] == 3 })
        }
    }

    @Test
    fun promotionRequiresEightyPercentConfirmedAndCanRecoverAfterErrors() {
        val history = repeated(ids.take(8)) + ids.filter { bands[it] == 2 }.take(5).map { correct(it, now) }
        val extra = ids.drop(8).take(2).map { correct(it, now) }
        assertEquals(2, target(1, history + extra))
        val wrong = Evidence(ids.first(), Skill.RECOGNITION, Prompt.TEXT_CHOICE, now, Outcome.INCORRECT)
        assertEquals(1, target(1, history + extra + wrong))
        val recovered = listOf(correct(ids.first(), now + 1), correct(ids.first(), now + 1 + 10 * 60_000L))
        assertEquals(2, target(1, history + extra + wrong + recovered))
    }

    @Test
    fun smallBandUsesItsActualPopulation() {
        val small = mapOf(ids[0] to 5, ids[1] to 5, ids[2] to 6)
        val history = repeated(ids.take(2))
        assertEquals(5, NewWordDifficulty(small, 5).targetBand(ReviewPolicy.states(history), history))
        val probed = history + correct(ids[2], now)
        assertEquals(6, NewWordDifficulty(small, 5).targetBand(ReviewPolicy.states(probed), probed))
        val wrong = Evidence(ids[2], Skill.RECOGNITION, Prompt.TEXT_CHOICE, now, Outcome.INCORRECT)
        assertEquals(5, NewWordDifficulty(small, 6).targetBand(ReviewPolicy.states(listOf(wrong)), listOf(wrong)))
    }

    @Test
    fun technicalRetriesDoNotChangeSelectionOrKnowledge() {
        val retry = ids.takeLast(4).map {
            Evidence(it, Skill.RECALL, Prompt.RUSSIAN_TO_HEBREW, 10, Outcome.TECHNICAL_RETRY)
        }
        assertTrue(ReviewPolicy.states(retry).isEmpty())
        assertEquals(plans(2), plans(2, retry))
    }

    @Test
    fun fullRecognitionBankMixesModesAndKeepsDifficultySelectedWords() {
        val tasks = AssessmentPlanner.plan(ids, ids.toSet(), emptyList(), emptySet(), now,
            difficulty = NewWordDifficulty(bands, 3))
        assertTrue(tasks.count { it.skill == Skill.RECOGNITION } >= 3)
        assertTrue(tasks.count { it.skill == Skill.RECALL } >= 3)
        assertEquals(plans(3).first().toSet(), tasks.map { it.wordId }.toSet())
        assertEquals(tasks, tasks.map { ReviewTask.fromKey(it.key) })
    }

    @Test
    fun existingStudyExposureAndLastWordRemainInUse() {
        val first = ids.first()
        val second = ids[1]
        val plan = StudyPlanner.plan(ids, emptyList(), mapOf(first to 10L), emptySet(), now,
            lastWord = second, difficulty = NewWordDifficulty(bands, 1))
        assertEquals(ids[2], plan.first())
        assertEquals(first, plan[3])
        assertTrue(second !in plan)
    }

    private fun plans(band: Int, history: List<Evidence> = emptyList(), order: List<String> = ids): List<List<String>> {
        val difficulty = NewWordDifficulty(bands, band)
        return listOf(
            StudyPlanner.plan(order, history, emptyMap(), emptySet(), now, difficulty = difficulty),
            AssessmentPlanner.plan(order, order.toSet(), history, emptySet(), now, difficulty = difficulty)
                .map { it.wordId },
        )
    }
}
