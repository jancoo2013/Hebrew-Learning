package com.jancoo.hebrewlearning

import com.jancoo.hebrewlearning.adaptive.Evidence
import com.jancoo.hebrewlearning.adaptive.Outcome
import com.jancoo.hebrewlearning.adaptive.Prompt
import com.jancoo.hebrewlearning.adaptive.Skill
import com.jancoo.hebrewlearning.data.VocabularyEntry
import kotlin.random.Random

/** Lexical starting difficulty only; never a certified language level. */
internal data class AdaptivePlacementResult(
    val selectedLevel: Int, val correct: Int, val suggestedBand: Int,
    val confirmedBand: Int?, val answered: Int, val unknown: Int = 0,
) {
    init {
        require(selectedLevel in 0..5 && suggestedBand in 1..6)
        require(answered in 0..30 && answered % 5 == 0 && correct in 0..answered)
        require(unknown in 0..(answered - correct))
        require(confirmedBand == null || confirmedBand == suggestedBand)
        require(if (selectedLevel == 0) answered == 0 && confirmedBand == null && suggestedBand == 1 else answered >= 5)
    }
}

internal data class PlacementRound(val tiers: List<Int>, val correct: List<Boolean>)
internal sealed interface PlacementDecision {
    data class Probe(val tiers: List<Int>, val screening: Boolean = false) : PlacementDecision
    data class Done(val result: AdaptivePlacementResult) : PlacementDecision
}

internal object AdaptivePlacement {
    // 5 is "unknown", not He; legacy level 5/6 must never be read as a named v2 level.
    val labels = listOf("Совсем не знаю", "Алеф", "Бет", "Гимель", "Далет", "Не знаю свой уровень")
    private val starts = mapOf(1 to 1, 2 to 4, 3 to 5, 4 to 6)
    private data class Observation(val tier: Int, val correct: Int)

    fun decide(level: Int, rounds: List<PlacementRound> = emptyList()): PlacementDecision {
        require(level in labels.indices)
        fun probe(tier: Int) = PlacementDecision.Probe(List(5) { tier })
        var total = 0
        var answered = 0
        fun finish(band: Int, confirmed: Int?) = PlacementDecision.Done(
            AdaptivePlacementResult(level, total, band, confirmed, answered))
        var decision: PlacementDecision = when (level) {
            0 -> finish(1, null)
            5 -> PlacementDecision.Probe((1..5).toList(), screening = true)
            else -> probe(starts.getValue(level))
        }
        val observations = mutableListOf<Observation>()
        for (round in rounds) {
            val expected = requireNotNull(decision as? PlacementDecision.Probe) { "Answers after completion" }
            require(round.tiers == expected.tiers && round.correct.size == 5) { "Unexpected placement round" }
            val correct = round.correct.count { it }
            total += correct
            answered += 5
            val tier = expected.tiers.first()
            if (expected.screening) {
                val firstMiss = round.correct.indexOfFirst { !it }
                decision = probe(if (firstMiss == -1) 6 else firstMiss + 1)
                continue
            }
            if (level == 5) {
                decision = if (correct >= 4) finish(tier, tier) else finish((tier - 1).coerceAtLeast(1), null)
                continue
            }
            observations += Observation(tier, correct)
            val same = observations.filter { it.tier == tier }
            val passed = same.sumOf { it.correct } >= 4 * same.size
            val confirmed = observations.groupBy { it.tier }.filterValues { samples ->
                samples.sumOf { it.correct } >= 4 * samples.size
            }.keys.maxOrNull()
            fun tried(band: Int) = observations.any { it.tier == band }
            decision = when {
                passed -> if (answered < 15 && tier < 6 && !tried(tier + 1)) probe(tier + 1)
                    else finish(requireNotNull(confirmed), confirmed)
                correct == 3 && same.size == 1 && answered < 15 -> probe(tier)
                confirmed != null -> finish(confirmed, confirmed)
                answered < 15 && tier > 1 && !tried(tier - 1) -> probe(tier - 1)
                else -> finish((tier - 1).coerceAtLeast(1), null)
            }
        }
        return decision
    }

    fun replay(level: Int, ids: IntArray, results: IntArray, bands: Map<String, Int>,
               eligible: Set<String>): PlacementDecision {
        require(ids.size == results.size && ids.size <= 15 && ids.size % 5 == 0)
        // Evidence uses a three-digit stable ID; actual membership is checked below.
        require(ids.toSet().size == ids.size && ids.all { it in 1..999 })
        require(results.all { it == 0 || it == 1 })
        val rounds = ids.indices.chunked(5).map { indices ->
            PlacementRound(indices.map {
                val id = wordId(ids[it])
                require(id in eligible && id in bands) { "Unknown or ineligible placement word: " + id }
                bands.getValue(id)
            }, indices.map { results[it] == 1 })
        }
        return decide(level, rounds)
    }

    fun pick(plan: PlacementDecision.Probe, entries: List<VocabularyEntry>, bands: Map<String, Int>,
             eligible: Set<String>, used: Set<String>, previous: Set<String>,
             random: Random = Random.Default): List<String> {
        require(plan.tiers.size == 5 && plan.tiers.all { it in 1..6 })
        require(entries.map { it.id }.distinct().size == entries.size)
        val excluded = used.toMutableSet()
        val counts = mutableMapOf<String, Int>()
        return plan.tiers.map { tier ->
            var pool = entries.filter { it.id in eligible && it.id !in excluded && bands[it.id] == tier }.sortedBy { it.id }
            check(pool.isNotEmpty()) { "No unused questions in exact tier " + tier }
            val fresh = pool.filter { it.id !in previous }
            if (fresh.isNotEmpty()) pool = fresh
            val min = pool.minOf { counts[it.categoryId] ?: 0 }
            val balanced = pool.filter { (counts[it.categoryId] ?: 0) == min }
            val chosen = balanced[random.nextInt(balanced.size)]
            excluded += chosen.id
            counts[chosen.categoryId] = (counts[chosen.categoryId] ?: 0) + 1
            chosen.id
        }
    }

    fun wordId(number: Int) = "he-" + number.toString().padStart(3, '0')
}

internal data class AdaptivePlacementSubmission private constructor(
    val result: AdaptivePlacementResult, val evidence: List<Evidence>,
) {
    companion object {
        fun calibrated(level: Int, ids: IntArray, results: IntArray, bands: Map<String, Int>,
                       eligible: Set<String>, atMs: Long): AdaptivePlacementSubmission {
            require(atMs >= 0)
            val decision = PlacementCalibration.replay(level, ids, results, bands, eligible)
                as? PlacementDecision.Done ?: error("Placement is not complete")
            // Explicit "I don't know" is evidence of not knowing this translation;
            // it counts as incorrect for learning, but is separately reported in the result.
            val evidence = ids.indices.map { i ->
                Evidence(AdaptivePlacement.wordId(ids[i]), Skill.RECOGNITION, Prompt.TEXT_CHOICE, atMs,
                    if (results[i] == 1) Outcome.CORRECT else Outcome.INCORRECT)
            }
            return AdaptivePlacementSubmission(decision.result, evidence)
        }

        fun fromResults(level: Int, ids: IntArray, results: IntArray, bands: Map<String, Int>,
                        eligible: Set<String>, atMs: Long): AdaptivePlacementSubmission {
            require(atMs >= 0)
            val result = (AdaptivePlacement.replay(level, ids, results, bands, eligible) as? PlacementDecision.Done)
                ?: error("Placement is not complete")
            val evidence = ids.indices.map { i ->
                Evidence(AdaptivePlacement.wordId(ids[i]), Skill.RECOGNITION, Prompt.TEXT_CHOICE, atMs,
                    if (results[i] == 1) Outcome.CORRECT else Outcome.INCORRECT)
            }
            return AdaptivePlacementSubmission(result.result, evidence)
        }
    }
}

/** Calibrated v3: self-report never bypasses easier vocabulary. Five independent
 * translations per tier, at least four correct, stop at the first failed tier.
 * The result is a starting recommendation, not an ulpan certificate. */
internal object PlacementCalibration {
    const val MAX_QUESTIONS = 30
    const val UNKNOWN = 2
    fun feedbackMs(correct: Boolean): Long = if (correct) 2000L else 3000L

    fun replay(level: Int, ids: IntArray, results: IntArray, bands: Map<String, Int>,
               eligible: Set<String>): PlacementDecision {
        require(level in AdaptivePlacement.labels.indices)
        require(ids.size == results.size && ids.size <= MAX_QUESTIONS && ids.size % 5 == 0)
        require(ids.toSet().size == ids.size && ids.all { it in 1..999 })
        require(results.all { it in 0..UNKNOWN })
        if (level == 0) {
            require(ids.isEmpty())
            return PlacementDecision.Done(AdaptivePlacementResult(0, 0, 1, null, 0))
        }
        var passed = 0
        var totalCorrect = 0
        var totalUnknown = 0
        val rounds = ids.indices.chunked(5)
        for ((index, positions) in rounds.withIndex()) {
            val band = index + 1
            require(passed == index) { "Answers after completion" }
            positions.forEach { i ->
                val id = AdaptivePlacement.wordId(ids[i])
                require(id in eligible && bands[id] == band) { "Unknown or out-of-order placement word: " + id }
            }
            val correct = positions.count { results[it] == 1 }
            totalCorrect += correct
            totalUnknown += positions.count { results[it] == UNKNOWN }
            if (correct < 4) {
                require(index == rounds.lastIndex) { "Answers after failed band" }
                return PlacementDecision.Done(AdaptivePlacementResult(level, totalCorrect,
                    passed.coerceAtLeast(1), passed.takeIf { it > 0 }, ids.size, totalUnknown))
            }
            passed++
        }
        return if (passed == 6) PlacementDecision.Done(AdaptivePlacementResult(level,
            totalCorrect, 6, 6, ids.size, totalUnknown))
        else PlacementDecision.Probe(List(5) { passed + 1 })
    }

    fun start(level: Int): PlacementDecision = replay(level, IntArray(0), IntArray(0), emptyMap(), emptySet())
}
