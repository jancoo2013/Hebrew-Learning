package com.jancoo.hebrewlearning.adaptive

import org.junit.Assert.*
import org.junit.Test

class PersonalLessonPlannerTest {
    private val ids = (1..524).map { "he-" + it.toString().padStart(3, '0') }
    private val valid = ids.toSet()
    private fun event(id: String, time: Long, outcome: Outcome) =
        Evidence(id, Skill.RECOGNITION, Prompt.TEXT_CHOICE, time, outcome)

    @Test fun initialLessonIntroducesThreeWordsAndTestsThemInTwoDirections() {
        val plan = PersonalLessonPlanner.plan(ids, valid, valid, valid, emptyList(), emptySet(), 0, null)
        assertEquals(3, plan.count { it.mode == LessonMode.INTRO })
        assertEquals(3, plan.count { it.mode == LessonMode.FORWARD })
        assertEquals(3, plan.count { it.mode == LessonMode.REVERSE })
        assertEquals(plan.size, plan.distinct().size)
        for (step in plan.filter { it.mode == LessonMode.INTRO }) {
            assertTrue(plan.indexOf(step) < plan.indexOf(step.copy(mode = LessonMode.FORWARD)))
        }
        assertTrue(plan.zipWithNext().none { (a,b) -> a.wordId == b.wordId })
    }

    @Test fun historicalMilestoneSurvivesLapseButLiveProgressFalls() {
        val id = StoryPolicy.cumulative(1).first()
        val history = listOf(event(id, 0, Outcome.CORRECT), event(id, 600_000, Outcome.CORRECT))
        val lapse = history + event(id, 600_001, Outcome.INCORRECT)
        assertEquals(LearningMilestone.CONSOLIDATED, PersonalLessonPlanner.milestones(valid, emptySet(), lapse)[id])
        assertTrue(id in StoryPolicy.confirmed(valid, history))
        assertFalse(id in StoryPolicy.confirmed(valid, lapse))
        val known = (StoryPolicy.cumulative(1) + ids).take(40).toSet()
        val a = ChapterProgressPolicy.calculate(valid, known, 0)
        val b = ChapterProgressPolicy.calculate(valid, known - id, 0)
        assertTrue(a.percent > b.percent)
        assertTrue(a.percent - b.percent <= 2)
        assertEquals(2, ChapterProgressPolicy.calculate(valid, emptySet(), 1).nextEpisode)
    }

    @Test fun newWordBudgetRespondsToDistinctAnswersAndIgnoresTechnicalRetries() {
        val success = ids.take(20).mapIndexed { i,id -> event(id, i.toLong(), Outcome.CORRECT) }
        val failure = ids.take(20).mapIndexed { i,id -> event(id, i.toLong(), Outcome.INCORRECT) }
        assertEquals(5, PersonalLessonPlanner.newBudget(success))
        assertEquals(1, PersonalLessonPlanner.newBudget(failure))
        assertEquals(5, PersonalLessonPlanner.newBudget(success + event(ids[0], 100, Outcome.TECHNICAL_RETRY)))
        assertEquals(3, PersonalLessonPlanner.newBudget(List(20) { event(ids[0], it.toLong(), Outcome.CORRECT) }))
    }

    @Test fun mixKeepsDueWordsAndHidesPrerequisites() {
        val history = ids.take(20).mapIndexed { i,id -> event(id, i.toLong(), Outcome.INCORRECT) }
        val focus = StoryPolicy.cumulative(1)
        val plan = PersonalLessonPlanner.plan(ids, valid, valid, emptySet(), history, emptySet(),
            1_000_000, null, focus)
        assertEquals(1, plan.count { it.mode == LessonMode.INTRO })
        assertTrue(plan.any { it.wordId in focus })
        assertTrue(plan.any { it.wordId !in focus })
        assertTrue(plan.none { it.mode == LessonMode.RECALL })
        assertTrue(plan.map { it.wordId }.distinct().size <= 10)
    }
}
