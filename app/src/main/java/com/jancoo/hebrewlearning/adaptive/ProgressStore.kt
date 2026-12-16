package com.jancoo.hebrewlearning.adaptive

import android.content.Context

/** Single local history; never writes recordings, transcripts or network data.
 * A corrupt history is not silently replaced with an empty one. */
internal class ProgressStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("heb_progress_v1", Context.MODE_PRIVATE)

    fun read(): List<Evidence> = synchronized(lock) {
        val raw = prefs.getString("events", "").orEmpty()
        if (raw.isEmpty()) emptyList() else raw.lineSequence().map {
            requireNotNull(EvidenceCodec.decode(it)) { "Invalid learning history" }
        }.toList()
    }

    fun appendOnce(receipt: String, event: Evidence): Boolean = synchronized(lock) {
        require(receipt.matches(Regex("[a-zA-Z0-9_-]{1,80}")))
        val key = "receipt_" + receipt
        if (prefs.getBoolean(key, false)) return@synchronized true
        read() // Validate existing records before modifying them.
        val raw = prefs.getString("events", "").orEmpty()
        val next = if (raw.isEmpty()) EvidenceCodec.encode(event) else raw + "\n" + EvidenceCodec.encode(event)
        prefs.edit().putString("events", next).putBoolean(key, true).commit()
    }

    private companion object { val lock = Any() }
}
