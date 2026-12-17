package com.jancoo.hebrewlearning.adaptive

/** Stage one only: recognition does not certify grammar or listening comprehension. */
internal object StoryPolicy {
    data class Episode(val number: Int, val threshold: Int, val required: Set<String>)
    private fun ids(vararg numbers: Int) = numbers.map { "he-" + it.toString().padStart(3, '0') }.toSet()
    val episodes = listOf(
        Episode(1, 80, ids(17, 5, 4, 66, 501, 80, 3, 82, 24, 87, 61, 25, 77, 502, 67, 35)),
        Episode(2, 180, ids(502, 9, 66, 212, 503, 18, 14, 15, 504, 34, 130, 8, 119, 226, 5, 77, 44, 23, 260, 64, 505)),
        Episode(3, 280, ids(18, 14, 49, 506, 504, 507, 508, 71, 215, 505, 25, 67, 66)),
        Episode(4, 390, ids(21, 69, 52, 57, 60, 505, 509, 87, 35, 442, 66, 501, 25, 71, 510, 511, 5, 297, 67, 4, 53, 77, 512, 513, 59, 294, 514, 254, 83, 264, 515, 516)),
        Episode(5, 500, ids(22, 112, 517, 253, 518, 4, 130, 34, 519, 66, 520, 104, 521, 522, 51, 64, 15, 59, 504, 119, 215, 523, 58, 33, 420, 37, 67, 413, 226, 53, 524))
    )
    private val originalIds = (1..524).map { "he-" + it.toString().padStart(3, '0') }.toSet()
    fun countingIds(catalogIds: Set<String>): Set<String> = catalogIds.intersect(originalIds)

    fun cumulative(number: Int): Set<String> = episodes.take(number).flatMap { it.required }.toSet()

    fun confirmed(catalogIds: Set<String>, history: List<Evidence>): Set<String> {
        val valid = countingIds(catalogIds)
        return ReviewPolicy.states(history).filter { (key, state) ->
            key.first in valid && key.second == Skill.RECOGNITION && state.streak >= 2
        }.keys.map { it.first }.toSet()
    }

    fun readyThrough(catalogIds: Set<String>, confirmed: Set<String>, previous: Int = 0): Int {
        val known = confirmed.intersect(countingIds(catalogIds))
        var ready = previous.coerceIn(0, episodes.size)
        for (episode in episodes.drop(ready)) {
            if (known.size < episode.threshold || !known.containsAll(cumulative(episode.number))) break
            ready = episode.number
        }
        return ready
    }

    fun focus(catalogIds: Set<String>, history: List<Evidence>, ready: Int, now: Long): Set<String> {
        val states = ReviewPolicy.states(history)
        val known = confirmed(catalogIds, history)
        val next = readyThrough(catalogIds, known, ready) + 1
        if (next > episodes.size) return emptySet()
        return (cumulative(next).intersect(catalogIds) - known).filter { id ->
            val state = states[id to Skill.RECOGNITION]
            state == null || state.dueMs <= now
        }.toSet()
    }

    // Bounded promotion within an existing scheduling class; no additional tasks.
    fun <T> promote(items: List<T>, preferred: Set<String>, budget: Int, id: (T) -> String): List<T> {
        if (budget <= 0 || preferred.isEmpty()) return items
        val targets = items.filter { id(it) in preferred }.take(budget)
        if (targets.isEmpty()) return items
        val remaining = items.filterNot { it in targets }.toMutableList()
        targets.forEachIndexed { index, item -> remaining.add(minOf(1 + index * 2, remaining.size), item) }
        return remaining
    }
}
