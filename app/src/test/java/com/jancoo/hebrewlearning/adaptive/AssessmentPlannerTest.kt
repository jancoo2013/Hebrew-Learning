package com.jancoo.hebrewlearning.adaptive

import org.junit.Assert.*
import org.junit.Test

class AssessmentPlannerTest {
    private val ids = (1..20).map { "he-" + it.toString().padStart(3, '0') }
    @Test fun initialPlanUsesOnlyEligibleModesAndPlacementPrior() {
        val tasks = AssessmentPlanner.plan(ids, setOf(ids[2]), emptyList(), setOf(ids[2]), 100L)
        assertEquals(10, tasks.size)
        assertEquals(ReviewTask(ids[2], Skill.RECOGNITION), tasks.first())
        assertTrue(tasks.drop(1).all { it.skill == Skill.RECALL })
        assertEquals(tasks, tasks.map { ReviewTask.fromKey(it.key) })
    }
    @Test fun freshSessionDoesNotStarveSpokenRecall() {
        val tasks = AssessmentPlanner.plan(ids, ids.take(15).toSet(), emptyList(), ids.take(5).toSet(), 100)
        assertEquals(10, tasks.size)
        assertTrue(tasks.count { it.skill == Skill.RECALL } >= 3)
        assertTrue(tasks.count { it.skill == Skill.RECOGNITION } >= 3)
        assertTrue(tasks.take(3).any { it.skill == Skill.RECALL })
        assertEquals(tasks.size, tasks.map { it.wordId }.distinct().size)
    }
    @Test fun fullRecognitionBankStillIncludesSpokenRecall() {
        val tasks = AssessmentPlanner.plan(ids, ids.toSet(), emptyList(), ids.take(5).toSet(), 100)
        assertEquals(10, tasks.size)
        assertTrue(tasks.count { it.skill == Skill.RECALL } >= 3)
        assertTrue(tasks.count { it.skill == Skill.RECOGNITION } >= 3)
        assertTrue(tasks.take(3).any { it.skill == Skill.RECALL })
        assertEquals(tasks.size, tasks.map { it.wordId }.distinct().size)
    }
    @Test fun dueWeakWordPrioritizedAndNoImmediateRepeat() {
        val history = listOf(Evidence(ids[0], Skill.RECALL, Prompt.RUSSIAN_TO_HEBREW, 10, Outcome.REVEALED, 2))
        val tasks = AssessmentPlanner.plan(ids, emptySet(), history, emptySet(), ReviewPolicy.DAY, ids[1])
        assertEquals(ids[0], tasks.first().wordId)
        assertFalse(tasks.any { it.wordId == ids[1] })
        assertEquals(tasks.size, tasks.map { it.wordId }.distinct().size)
    }
    @Test fun knownRecognitionAllowsRecallWithoutTreatingRecognitionAsRecall() {
        val id = ids.first()
        val history = listOf(Evidence(id, Skill.RECOGNITION, Prompt.TEXT_CHOICE, 100, Outcome.CORRECT))
        val tasks = AssessmentPlanner.plan(listOf(id), setOf(id), history, emptySet(), 101)
        assertEquals(Skill.RECALL, tasks.single().skill)
        assertFalse(ReviewPolicy.states(history).containsKey(id to Skill.RECALL))
    }
}
