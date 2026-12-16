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

    @Test fun allAmbiguousWordsRemainRecognitionOnly() {
        val tasks = AssessmentPlanner.plan(ids, ids.toSet(), emptyList(), emptySet(), 100, recallIds = emptySet())
        assertEquals(10, tasks.size)
        assertTrue(tasks.all { it.skill == Skill.RECOGNITION })
    }
}
