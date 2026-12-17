package com.jancoo.hebrewlearning.adaptive

internal data class ChapterProgress(val nextEpisode: Int?, val percent: Int)

internal object ChapterProgressPolicy {
    fun calculate(valid: Set<String>, confirmed: Set<String>, ready: Int): ChapterProgress {
        val current = ready.coerceIn(0, StoryPolicy.episodes.size)
        val next = StoryPolicy.episodes.getOrNull(current) ?: return ChapterProgress(null, 100)
        val baseline = StoryPolicy.episodes.getOrNull(current - 1)?.threshold ?: 0
        val span = next.threshold - baseline
        val known = confirmed.intersect(StoryPolicy.countingIds(valid))
        val missing = (StoryPolicy.cumulative(next.number) - known).size
        // One lost prerequisite costs at most one word of the current interval.
        val ordinary = (known.size - baseline).coerceIn(0, span)
        val gate = (span - missing).coerceIn(0, span)
        val percent = (100 * minOf(ordinary, gate) / span).coerceIn(0, 99)
        return ChapterProgress(next.number, percent)
    }
}
