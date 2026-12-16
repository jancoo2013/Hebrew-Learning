package com.jancoo.hebrewlearning.adaptive

import org.junit.Assert.*
import org.junit.Test

class RecallEligibilityTest {
    private val ids = (1..20).map { "he-" + it.toString().padStart(3, '0') }

    @Test fun mixingNeverConvertsIneligibleWordsToRecall() {
        val recall = ids.takeLast(4).toSet()
        val tasks = AssessmentPlanner.plan(ids, ids.toSet(), emptyList(), emptySet(), 100, recallIds = recall)
        assertEquals(10, tasks.size)
        assertTrue(tasks.count { it.skill == Skill.RECALL } >= 3)
        assertTrue(tasks.filter { it.skill == Skill.RECALL }.all { it.wordId in recall })
        assertEquals(tasks.size, tasks.map { it.wordId }.distinct().size)
    }

    @Test fun sparseEligibleWordsOutsideInitialSelectionPreserveDueFirstAndFillBothModes() {
        val recall = ids.takeLast(3).toSet()
        val due = Evidence(ids.first(), Skill.RECOGNITION, Prompt.TEXT_CHOICE, 1, Outcome.INCORRECT)
        val plan = AssessmentPlanner.plan(ids, ids.toSet(), listOf(due), emptySet(),
            600_001L, recallIds = recall)
        assertEquals(ReviewTask(ids.first(), Skill.RECOGNITION), plan.first())
        assertEquals(3, plan.count { it.skill == Skill.RECALL })
        assertEquals(recall, plan.filter { it.skill == Skill.RECALL }.map { it.wordId }.toSet())
        assertEquals(10, plan.map { it.wordId }.distinct().size)
        assertTrue(plan.take(3).any { it.skill == Skill.RECALL })
    }

    @Test fun fewerEligibleWordsDoNotCauseDuplicateOrInvalidRecall() {
        val recall = setOf(ids.last())
        val plan = AssessmentPlanner.plan(ids, ids.toSet(), emptyList(), emptySet(), 100, recallIds = recall)
        assertEquals(10, plan.size)
        assertEquals(listOf(ids.last()), plan.filter { it.skill == Skill.RECALL }.map { it.wordId })
        assertEquals(10, plan.map { it.wordId }.distinct().size)
    }

    @Test fun allAmbiguousWordsRemainRecognitionOnly() {
        val tasks = AssessmentPlanner.plan(ids, ids.toSet(), emptyList(), emptySet(), 100, recallIds = emptySet())
        assertEquals(10, tasks.size)
        assertTrue(tasks.all { it.skill == Skill.RECOGNITION })
    }
}
