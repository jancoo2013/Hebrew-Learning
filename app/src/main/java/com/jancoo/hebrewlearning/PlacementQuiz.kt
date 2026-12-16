package com.jancoo.hebrewlearning

import kotlin.math.abs
import kotlin.random.Random

/** Select a new five-item quiz from the current difficulty metadata and curated bank. */
internal object PlacementQuiz {
    fun pick(level: Int, bank: Map<String, PlacementQuestion>, bands: Map<String, Int>,
             previous: Set<String> = emptySet(), random: Random = Random.Default): List<String> {
        require(level in 1..6)
        val ranked = bank.keys.filter { (bands[it] ?: 0) in 1..6 }
            .shuffled(random).sortedBy { abs(bands.getValue(it) - level) }
        if (ranked.size < 5) return Placement.questions(level).map { it.id }.filter { it in bank }.shuffled(random)
        val selected = ranked.take(5).toMutableList()
        if (selected.toSet() == previous) {
            ranked.firstOrNull { it !in selected }?.let { selected[selected.lastIndex] = it }
        }
        return selected.shuffled(random)
    }

    fun restore(ids: List<String>, bank: Map<String, PlacementQuestion>, seed: Long): List<PlacementQuestion> =
        ids.mapIndexedNotNull { index, id ->
            bank[id]?.let { question ->
                val correct = question.options[question.correct]
                val options = question.options.shuffled(Random(seed + index))
                PlacementQuestion(id, options, options.indexOf(correct))
            }
        }
}
