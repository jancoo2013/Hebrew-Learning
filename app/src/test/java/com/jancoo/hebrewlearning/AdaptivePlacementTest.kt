package com.jancoo.hebrewlearning

import com.jancoo.hebrewlearning.data.CatalogRepository
import com.jancoo.hebrewlearning.data.CatalogState
import java.io.File
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class AdaptivePlacementTest {
    private val catalog by lazy {
        val assets = File(checkNotNull(System.getProperty("catalogAssetsDir")))
        (CatalogRepository { File(assets, it).inputStream() }.load() as CatalogState.Ready).catalog
    }
    private val bank by lazy { RecognitionBank.questions(catalog.entries) }
    private val bands get() = catalog.difficultyBands

    @Test fun allSixChoicesAndAllScorePathsTerminateWithEvidence() {
        var terminal = 0
        fun walk(level: Int, ids: IntArray, outcomes: IntArray) {
            when (val decision = AdaptivePlacement.replay(level, ids, outcomes, bands, bank.keys)) {
                is PlacementDecision.Done -> {
                    terminal++
                    val r = decision.result
                    assertEquals(level, r.selectedLevel)
                    assertEquals(ids.size, r.answered)
                    assertEquals(outcomes.sum(), r.correct)
                    assertTrue(r.suggestedBand in 1..6)
                    assertTrue(r.answered <= if (level == 5) 10 else 15)
                    if (r.confirmedBand != null) {
                        val relevant = ids.indices.chunked(5).filter { indices ->
                            indices.all { bands[AdaptivePlacement.wordId(ids[it])] == r.confirmedBand }
                        }.flatten()
                        assertTrue(relevant.isNotEmpty())
                        assertTrue(relevant.count { outcomes[it] == 1 } * 5 >= relevant.size * 4)
                    }
                    val submission = AdaptivePlacementSubmission.fromResults(level, ids, outcomes, bands, bank.keys, 100)
                    assertEquals(r, submission.result)
                    assertEquals(ids.map(AdaptivePlacement::wordId), submission.evidence.map { it.wordId })
                }
                is PlacementDecision.Probe -> {
                    assertTrue(ids.size < if (level == 5) 10 else 15)
                    val used = ids.map(AdaptivePlacement::wordId).toSet()
                    val next = AdaptivePlacement.pick(decision, catalog.entries, bands, bank.keys, used, emptySet(), Random(ids.size))
                    assertTrue(next.none { it in used })
                    assertEquals(decision.tiers, next.map { bands.getValue(it) })
                    assertEquals(next, AdaptivePlacement.pick(decision, catalog.entries.reversed(), bands,
                        bank.keys, used, emptySet(), Random(ids.size)))
                    val numbers = next.map { it.removePrefix("he-").toInt() }.toIntArray()
                    val cases = if (decision.screening) (0..31).map { mask ->
                        IntArray(5) { if (mask and (1 shl it) != 0) 1 else 0 }
                    } else (0..5).map { n -> IntArray(5) { if (it < n) 1 else 0 } }
                    cases.forEach { walk(level, ids + numbers, outcomes + it) }
                }
            }
        }
        (0..5).forEach { walk(it, IntArray(0), IntArray(0)) }
        assertEquals(652, terminal)
    }

    @Test fun betPerfectScoreDoesNotConfirmNextTierWithoutTestingIt() {
        val ids = ((351..355) + (401..405)).toIntArray()
        val first = AdaptivePlacement.replay(2, ids.take(5).toIntArray(), IntArray(5) { 1 }, bands, bank.keys)
        assertEquals(PlacementDecision.Probe(List(5) { 5 }), first)
        val result = AdaptivePlacementSubmission.fromResults(2, ids, IntArray(10) { if (it < 5) 1 else 0 },
            bands, bank.keys, 100).result
        assertEquals(2, result.selectedLevel)
        assertEquals(4, result.suggestedBand)
        assertEquals(4, result.confirmedBand)
        assertEquals(10, result.answered)
    }

    @Test fun wrongTierRepeatedWordAndIncompleteQuizCannotBeCommitted() {
        val wrong = intArrayOf(1, 2, 3, 4, 5)
        assertTrue(runCatching { AdaptivePlacement.replay(2, wrong, IntArray(5) { 1 }, bands, bank.keys) }.isFailure)
        val repeated = IntArray(5) { 351 }
        assertTrue(runCatching { AdaptivePlacement.replay(2, repeated, IntArray(5) { 1 }, bands, bank.keys) }.isFailure)
        assertTrue(runCatching { AdaptivePlacementSubmission.fromResults(2, (351..355).toList().toIntArray(),
            IntArray(5) { 1 }, bands, bank.keys, 100) }.isFailure)
        val plan = PlacementDecision.Probe(List(5) { 6 })
        assertTrue(runCatching { AdaptivePlacement.pick(plan, catalog.entries, bands,
            bank.keys.filter { bands[it] != 6 }.toSet(), emptySet(), emptySet()) }.isFailure)
    }

    @Test fun expandedStoryIdsAreAcceptedOnlyWhenPresentAndEligible() {
        val newIds = catalog.entries.filter {
            it.id.removePrefix("he-").toInt() > 500 && bands[it.id] == 4
        }.take(5).map { it.id.removePrefix("he-").toInt() }.toIntArray()
        assertEquals(5, newIds.size)
        val passed = IntArray(5) { 1 }
        assertEquals(PlacementDecision.Probe(List(5) { 5 }),
            AdaptivePlacement.replay(2, newIds, passed, bands, bank.keys))
        val next = AdaptivePlacement.pick(PlacementDecision.Probe(List(5) { 5 }),
            catalog.entries, bands, bank.keys, newIds.map(AdaptivePlacement::wordId).toSet(),
            emptySet(), Random(42)).map { it.removePrefix("he-").toInt() }.toIntArray()
        val submission = AdaptivePlacementSubmission.fromResults(2, newIds + next,
            passed + IntArray(5), bands, bank.keys, 100)
        assertEquals(4, submission.result.confirmedBand)
        assertEquals((newIds + next).map(AdaptivePlacement::wordId), submission.evidence.map { it.wordId })
        val excluded = bank.keys - AdaptivePlacement.wordId(newIds.first())
        assertTrue(runCatching { AdaptivePlacement.replay(2, newIds, passed, bands, excluded) }.isFailure)
        assertTrue(runCatching { AdaptivePlacement.replay(2, newIds, passed,
            bands - AdaptivePlacement.wordId(newIds.first()), bank.keys) }.isFailure)
        val unknown = newIds.copyOf().apply { this[0] = 999 }
        assertTrue(runCatching { AdaptivePlacement.replay(2, unknown, passed, bands, bank.keys) }.isFailure)
        val invalid = newIds.copyOf().apply { this[0] = 1000 }
        assertTrue(runCatching { AdaptivePlacement.replay(2, invalid, passed, bands, bank.keys) }.isFailure)
    }

    @Test fun borderlineRoundRequiresEightCorrectAcrossTenDifferentWords() {
        val ids = (351..360).toList().toIntArray()
        val first = AdaptivePlacement.replay(2, ids.take(5).toIntArray(), intArrayOf(1,1,1,0,0), bands, bank.keys)
        assertEquals(PlacementDecision.Probe(List(5) { 4 }), first)
        val next = AdaptivePlacement.replay(2, ids, intArrayOf(1,1,1,0,0,1,1,1,1,1), bands, bank.keys)
        assertEquals(PlacementDecision.Probe(List(5) { 5 }), next)
    }

    @Test fun placementByDurationStopsAtTenForAllScreeningPatternsAndConfirmationScores() {
        // Use the actual expanded application catalog and its isolated recognition bank.
        val assets = File(checkNotNull(System.getProperty("catalogAssetsDir")))
        val expanded = (CatalogRepository({ File(assets, it).inputStream() }, expanded = true)
            .load() as CatalogState.Ready).catalog
        val eligible = placementQuestions(expanded.entries, expanded.rootRuntime).keys
        val bands = expanded.difficultyBands
        val rng = Random(91)
        assertTrue(PlacementCalibration.start(0) is PlacementDecision.Done)
        assertEquals(5, PlacementCalibration.experienceLabels.size)
        val expected = listOf(listOf(1,1,2,2,3), listOf(1,2,2,3,3), List(5) { 4 }, listOf(5,5,5,6,6))
        for (self in 1..4) for (mask in 0..31) {
            val first = PlacementCalibration.start(self) as PlacementDecision.Probe
            assertEquals(expected[self - 1], first.tiers)
            val words = AdaptivePlacement.pick(first, expanded.entries, bands, eligible,
                emptySet(), emptySet(), rng)
            val ids = words.map { it.removePrefix("he-").toInt() }.toIntArray()
            val answers = IntArray(5) { if ((mask and (1 shl it)) != 0) 1 else 2 }
            val correct = answers.count { it == 1 }
            val target = when (self) {
                1, 2 -> if (correct >= 4) 3 else if (correct >= 2) 2 else 1
                3 -> if (correct >= 4) 4 else if (correct >= 2) 3 else 2
                else -> if (correct >= 4 && answers[3] == 1 && answers[4] == 1) 6
                    else if (correct >= 3) 5 else if (correct == 2) 4 else 2
            }
            val next = PlacementCalibration.replay(self, ids, answers, bands, eligible) as PlacementDecision.Probe
            assertEquals(List(5) { target }, next.tiers)
            val extra = AdaptivePlacement.pick(next, expanded.entries, bands, eligible,
                words.toSet(), emptySet(), rng)
            val all = ids + extra.map { it.removePrefix("he-").toInt() }.toIntArray()
            assertEquals(10, all.toSet().size)
            for (score in 0..5) {
                val results = answers + IntArray(5) { if (it < score) 1 else 0 }
                val submission = AdaptivePlacementSubmission.calibrated(self, all, results, bands, eligible, 100)
                val result = submission.result
                assertEquals(10, result.answered)
                assertEquals(10, submission.evidence.size)
                assertEquals(if (score >= 4) target else (target - if (score <= 1) 2 else 1).coerceAtLeast(1),
                    result.suggestedBand)
                assertEquals(target.takeIf { score >= 4 }, result.confirmedBand)
                assertEquals(results.count { it == 2 }, result.unknown)
                assertEquals(results.count { it == 1 }, result.correct)
            }
            assertTrue(runCatching {
                PlacementCalibration.replay(self, all + ids, IntArray(15), bands, eligible)
            }.isFailure)
        }
    }
}
