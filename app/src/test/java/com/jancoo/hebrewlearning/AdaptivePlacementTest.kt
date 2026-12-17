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

    @Test fun calibratedPlacementNeverSkipsLowerBandsOrPromotesOnFailure() {
        val rng = Random(91)
        for (self in 1..5) {
            for (passed in 0..6) {
                var ids = IntArray(0)
                var answers = IntArray(0)
                var decision = PlacementCalibration.start(self)
                repeat(if (passed == 6) 6 else passed + 1) { round ->
                    val plan = decision as PlacementDecision.Probe
                    assertEquals(List(5) { round + 1 }, plan.tiers)
                    val words = AdaptivePlacement.pick(plan, catalog.entries, bands, bank.keys,
                        ids.map(AdaptivePlacement::wordId).toSet(), emptySet(), rng)
                    ids += words.map { it.removePrefix("he-").toInt() }.toIntArray()
                    answers += if (round < passed) intArrayOf(1,1,1,1,0) else intArrayOf(1,1,1,0,2)
                    decision = PlacementCalibration.replay(self, ids, answers, bands, bank.keys)
                }
                val result = (decision as PlacementDecision.Done).result
                assertEquals(passed.coerceAtLeast(1), result.suggestedBand)
                assertEquals(passed.takeIf { it > 0 }, result.confirmedBand)
                assertEquals(if (passed < 6) 1 else 0, result.unknown)
                assertEquals(answers.count { it == 1 }, result.correct)
                val submission = AdaptivePlacementSubmission.calibrated(self, ids, answers, bands, bank.keys, 100)
                assertEquals(result, submission.result)
                assertEquals(answers.size, submission.evidence.size)
            }
        }
    }
}
