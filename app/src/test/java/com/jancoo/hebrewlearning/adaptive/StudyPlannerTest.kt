package com.jancoo.hebrewlearning.adaptive

import org.junit.Assert.*
import org.junit.Test

class StudyPlannerTest {
    private val ids = (1..20).map { "he-" + it.toString().padStart(3, '0') }

    @Test fun weakDueWordBeforeNewWords() {
        val event = Evidence(ids[7], Skill.RECALL, Prompt.RUSSIAN_TO_HEBREW, 100, Outcome.REVEALED, 2)
        val plan = StudyPlanner.plan(ids, listOf(event), emptyMap(), setOf(ids[8]), ReviewPolicy.DAY)
        assertEquals(ids[7], plan.first())
        assertEquals(ids[8], plan[1])
        assertEquals(10, plan.size)
        assertEquals(10, plan.distinct().size)
    }

    @Test fun viewingDoesNotCreateMastery() {
        val plan = StudyPlanner.plan(ids, emptyList(), mapOf(ids[0] to 100L), emptySet(), 200, ids[0])
        assertFalse(ids[0] in plan)
        assertTrue(ReviewPolicy.states(emptyList()).isEmpty())
    }

    @Test fun smallCategoryCanStillComplete() {
        assertEquals(ids.take(1), StudyPlanner.plan(ids.take(1), emptyList(), emptyMap(), emptySet(), 100, ids[0]))
        assertEquals(2, StudyPlanner.plan(ids.take(2), emptyList(), mapOf(ids[0] to 10L), emptySet(), 100).size)
    }
}
