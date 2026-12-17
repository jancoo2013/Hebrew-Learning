package com.jancoo.hebrewlearning.adaptive

import org.junit.Assert.*
import org.junit.Test

class StoryPolicyTest {
    private val catalog = (1..524).map { "he-" + it.toString().padStart(3, '0') }.toSet()
    private fun atLeast(n: Int, required: Set<String>, excluded: Set<String> = emptySet()) =
        (required + catalog.filterNot { it in required || it in excluded }.take(n - required.size)).toSet()

    @Test fun thresholdsAndVocabularyAreBothRequired() {
        assertEquals(listOf(80,180,280,390,500), StoryPolicy.episodes.map { it.threshold })
        assertEquals(listOf(16,33,39,60,78), (1..5).map { StoryPolicy.cumulative(it).size })
        for (ep in StoryPolicy.episodes) {
            val required = StoryPolicy.cumulative(ep.number)
            assertTrue(catalog.containsAll(required))
            assertEquals(ep.number, StoryPolicy.readyThrough(catalog, atLeast(ep.threshold, required)))
            assertTrue(StoryPolicy.readyThrough(catalog, atLeast(ep.threshold-1, required)) < ep.number)
            val omitted = required.first()
            assertTrue(StoryPolicy.readyThrough(catalog, atLeast(ep.threshold, required-omitted, setOf(omitted))) < ep.number)
        }
    }

    @Test fun earlyRepeatsAndViewsAreNotEvidenceAndReadinessPersists() {
        val id = StoryPolicy.episodes.first().required.first()
        fun event(at: Long, outcome: Outcome) = Evidence(id, Skill.RECOGNITION, Prompt.TEXT_CHOICE, at, outcome)
        val early = listOf(event(0, Outcome.CORRECT), event(1, Outcome.CORRECT))
        assertFalse(id in StoryPolicy.confirmed(catalog, early))
        assertTrue(id !in StoryPolicy.focus(catalog, early, 0, 1))
        val spaced = early + event(600_000, Outcome.CORRECT)
        assertTrue(id in StoryPolicy.confirmed(catalog, spaced))
        assertFalse(id in StoryPolicy.confirmed(catalog, spaced + event(600_001, Outcome.INCORRECT)))
        assertEquals(2, StoryPolicy.readyThrough(catalog, emptySet(), 2))
    }

    @Test fun onlyNextEpisodeIsPrioritizedAndOrdinaryWordsRemain() {
        val focus = StoryPolicy.focus(catalog, emptyList(), 0, 0)
        assertEquals(StoryPolicy.cumulative(1), focus)
        val ids = catalog.sorted()
        val ranked = StoryPolicy.promote(ids, focus, 2) { it }
        assertEquals(ids.toSet(), ranked.toSet())
        assertEquals(ids.size, ranked.size)
        assertEquals(ids.first(), ranked.first())
        val study = StudyPlanner.plan(ids, emptyList(), emptyMap(), emptySet(), 0, storyFocus = focus)
        assertEquals(10, study.distinct().size)
        assertTrue(study.any { it in focus })
        assertTrue(study.any { it !in focus })
        val tasks = AssessmentPlanner.plan(ids, catalog, emptyList(), emptySet(), 0, recallIds = emptySet(), storyFocus = focus)
        assertEquals(10, tasks.map { it.wordId }.distinct().size)
        assertTrue(tasks.any { it.wordId in focus })
        assertTrue(tasks.any { it.wordId !in focus })
    }
}
