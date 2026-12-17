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

    fun load(bands: Map<String, Int>, history: List<Evidence>? = null): DifficultyState = synchronized(lock) {
        val events = history ?: progress.read()
        read()?.let {
            if (prefs.getInt("difficulty_catalog_version", 0) != 2) {
                // The same word IDs now have calibrated bands. Keep the existing setting,
                // but do not apply old evidence as a new promotion window.
                val migrated = save(it.copy(since = events.size))
                check(prefs.edit().putInt("difficulty_catalog_version", 2).commit())
                return@synchronized migrated
            }
            return@synchronized it
        }
        val initial = prefs.getInt("placement_band", 0)
        val target = if (bands.isEmpty()) initial.coerceIn(1, 6)
            else NewWordDifficulty(bands, initial).targetBand(ReviewPolicy.states(events), events)
        val initialState = save(DifficultyState(target, events.size))
        check(prefs.edit().putInt("difficulty_catalog_version", 2).commit())
        initialState
    }

    fun manual(bands: Map<String, Int>, requested: Int): DifficultyState = synchronized(lock) {
        val history = progress.read()
        val current = load(bands, history)
        val next = SharedDifficultyPolicy.manual(current, requested, history.size)
        if (next == current) current else save(next)
    }

    fun afterAssessment(bands: Map<String, Int>, history: List<Evidence>): DifficultyState = synchronized(lock) {
        val current = load(bands, history)
        // A late result from an older screen must not move a newer evidence cursor backwards.
        if (history.size < current.since) return@synchronized current
        val next = SharedDifficultyPolicy.evaluate(current, bands, history)
        if (next == current) current else save(next)
    }

    private companion object { val lock = Any() }
}
