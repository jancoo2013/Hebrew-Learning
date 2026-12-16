package com.jancoo.hebrewlearning.adaptive

import android.content.Context
import android.content.SharedPreferences

/** One locally persisted band for both planners. Write band and evidence cursor together.
 * Called from the UI's single active assessment or study screen. */
internal class SharedDifficultyStore(context: Context) {
    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
    private val progress = ProgressStore(context.applicationContext)

    fun read(): DifficultyState? {
        if (!prefs.contains("difficulty_current") || !prefs.contains("difficulty_since")) return null
        val band = prefs.getInt("difficulty_current", 1)
        val since = prefs.getInt("difficulty_since", 0)
        require(band in 1..6 && since >= 0) { "Invalid difficulty state" }
        return DifficultyState(band, since)
    }

    private fun save(state: DifficultyState): DifficultyState {
        check(prefs.edit().putInt("difficulty_current", state.band)
            .putInt("difficulty_since", state.since).commit()) { "Cannot save difficulty" }
        return state
    }

    fun load(bands: Map<String, Int>, history: List<Evidence> = progress.read()): DifficultyState {
        read()?.let { return it }
        val initial = prefs.getInt("placement_band", 0)
        val target = if (bands.isEmpty()) initial.coerceIn(1, 6)
            else NewWordDifficulty(bands, initial).targetBand(ReviewPolicy.states(history), history)
        return save(DifficultyState(target, history.size))
    }

    fun manual(bands: Map<String, Int>, requested: Int): DifficultyState {
        val history = progress.read()
        val current = load(bands, history)
        val next = SharedDifficultyPolicy.manual(current, requested, history.size)
        return if (next == current) current else save(next)
    }

    fun afterAssessment(bands: Map<String, Int>, history: List<Evidence>): DifficultyState {
        val current = load(bands, history)
        val next = SharedDifficultyPolicy.evaluate(current, bands, history)
        return if (next == current) current else save(next)
    }
}
