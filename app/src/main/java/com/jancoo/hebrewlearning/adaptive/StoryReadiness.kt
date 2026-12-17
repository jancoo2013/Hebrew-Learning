package com.jancoo.hebrewlearning.adaptive

import android.content.Context

/** Local monotonic readiness marker; not a playback or viewing receipt. */
internal object StoryReadiness {
    private const val KEY = "story_ready_through_v1"
    @Synchronized
    fun refresh(context: Context, catalogIds: Set<String>, history: List<Evidence>): Int {
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        val previous = prefs.getInt(KEY, 0).coerceIn(0, StoryPolicy.episodes.size)
        val next = StoryPolicy.readyThrough(catalogIds, StoryPolicy.confirmed(catalogIds, history), previous)
        if (next > previous) check(prefs.edit().putInt(KEY, next).commit()) { "Could not save story readiness" }
        return next
    }
}
