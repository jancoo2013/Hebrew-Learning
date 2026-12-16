package com.jancoo.hebrewlearning

import com.jancoo.hebrewlearning.adaptive.*
import com.jancoo.hebrewlearning.data.*
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class IntegratedLearningRegressionTest {
    private val catalog by lazy {
        val assets = File(checkNotNull(System.getProperty("catalogAssetsDir")))
        (CatalogRepository { File(assets, it).inputStream() }.load() as CatalogState.Ready).catalog
    }
    private val ids get() = catalog.entries.map { it.id }
    private val bands get() = catalog.difficultyBands
    private val bank by lazy { RecognitionBank.questions(catalog.entries) }
    private val recall by lazy { SpokenPromptEligibility.ids(catalog.entries) }
    private fun event(id: String, at: Long, outcome: Outcome) =
        Evidence(id, Skill.RECOGNITION, Prompt.TEXT_CHOICE, at, outcome)

    @Test fun placementSamplesAllBandsWithoutImmediateRepeatAndScoresDisplayedOptions() {
        for (level in 1..6) {
            var previous = emptySet<String>()
            val observed = mutableSetOf<String>()
            for (seed in 0..39) {
                val chosen = PlacementQuiz.pick(level, bank, bands, previous, Random(seed))
                assertEquals("level=$level seed=$seed", 5, chosen.distinct().size)
                assertNotEquals(previous, chosen.toSet())
                val available = bands.values.count { it == level }
                assertTrue(chosen.count { bands[it] == level } >= minOf(5, available) - 1)
                val restored = PlacementQuiz.restore(chosen, bank, seed.toLong())
                assertEquals(restored, PlacementQuiz.restore(chosen, bank, seed.toLong()))
                val outcomes = restored.mapIndexed { i, q ->
                    assertEquals(bank.getValue(q.id).options[bank.getValue(q.id).correct], q.options[q.correct])
                    val answer = if (i % 2 == 0) q.correct else (q.correct + 1) % 3
                    if (answer == q.correct) 1 else 0
                }.toIntArray()
                val submission = PlacementSubmission.fromResults(level,
                    chosen.map { it.substringAfter("he-").toInt() }.toIntArray(), outcomes, 100)
                assertEquals(chosen, submission.evidence.map { it.wordId })
                assertEquals(3, submission.result.correct)
                assertEquals(2, submission.evidence.count { it.outcome == Outcome.INCORRECT })
                assertTrue(submission.evidence.all { it.skill == Skill.RECOGNITION })
                previous = chosen.toSet()
                observed.addAll(chosen)
            }
            assertTrue("No variation at band $level", observed.size > 5)
        }
    }

    @Test fun fullCatalogMixedSessionsNeverAskAmbiguousIsolatedWords() {
        val ambiguous = catalog.entries.filter { ';' in it.translation || it.categoryId == "relations" }
        assertTrue(ambiguous.isNotEmpty())
        assertTrue(ambiguous.none { it.id in recall })
        for (level in 1..6) {
            val difficulty = NewWordDifficulty(bands, level, fixedTarget = level)
            val plan = AssessmentPlanner.plan(ids, bank.keys, emptyList(), emptySet(), 100,
                difficulty = difficulty, recallIds = recall)
            assertEquals(10, plan.size)
            assertEquals(10, plan.map { it.wordId }.distinct().size)
            assertTrue("Fewer than three oral tasks at $level", plan.count { it.skill == Skill.RECALL } >= 3)
            assertTrue("Fewer than three translation tasks at $level", plan.count { it.skill == Skill.RECOGNITION } >= 3)
            assertTrue(plan.all { if (it.skill == Skill.RECALL) it.wordId in recall else it.wordId in bank })
        }
    }

    @Test fun changingLevelUsesNewTargetButWeakEarlierWordsStillWinReviewSlots() {
        val weak = ids.first { bands[it] == 1 }
        val history = listOf(event(weak, 1, Outcome.INCORRECT))
        val now = 600_001L
        for (level in listOf(1, 3, 6)) {
            val difficulty = NewWordDifficulty(bands, level, fixedTarget = level)
            val assessment = AssessmentPlanner.plan(ids, bank.keys, history, emptySet(), now,
                difficulty = difficulty, recallIds = recall)
            assertEquals(weak, assessment.first().wordId)
            assertTrue(assessment.any { bands[it.wordId] == level && it.wordId != weak })
            val study = StudyPlanner.plan(ids, history, emptyMap(), emptySet(), now,
                difficulty = difficulty)
            assertEquals(weak, study.first())
            assertTrue(study.any { bands[it] == level && it != weak })
        }
    }

    @Test fun manySessionsDiscoverNewWordsWithoutInflatingKnowledgeOrLosingHistory() {
        val history = mutableListOf<Evidence>()
        val encountered = mutableSetOf<String>()
        var last: String? = null
        var level = DifficultyState(2, 0)
        for (session in 0..24) {
            val now = 1L + session * ReviewPolicy.DAY
            val tasks = AssessmentPlanner.plan(ids, bank.keys, history, emptySet(), now, last,
                NewWordDifficulty(bands, level.band, fixedTarget = level.band), recall)
            assertEquals(10, tasks.size)
            assertEquals(10, tasks.map { it.wordId }.distinct().size)
            assertNotEquals(last, tasks.first().wordId)
            for ((i, task) in tasks.withIndex()) {
                encountered += task.wordId
                history += if (task.skill == Skill.RECOGNITION)
                    event(task.wordId, now + i, if (i % 4 == 0) Outcome.INCORRECT else Outcome.CORRECT)
                else Evidence(task.wordId, Skill.RECALL, Prompt.RUSSIAN_TO_HEBREW, now + i,
                    if (i % 2 == 0) Outcome.TECHNICAL_RETRY else Outcome.ASR_MATCH)
            }
            last = tasks.last().wordId
            level = SharedDifficultyPolicy.evaluate(level, bands, history)
            assertTrue(level.band in 1..6)
        }
        assertEquals(250, history.size)
        assertTrue("Only ${encountered.size} distinct words in 25 sessions", encountered.size >= 35)
        val overview = ProgressOverview.from(ids.toSet(), emptySet(), history)
        assertTrue(overview.confirmed.all { it in overview.tested })
        assertTrue(overview.viewed.isEmpty())
        assertEquals(250, overview.answers)
        assertTrue(ReviewPolicy.states(history).filterKeys { it.second == Skill.RECALL }.values.all { it.streak == 0 })
        assertTrue(history.all { EvidenceCodec.decode(EvidenceCodec.encode(it)) == it })
    }
}
