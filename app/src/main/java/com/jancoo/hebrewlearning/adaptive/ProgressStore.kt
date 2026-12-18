package com.jancoo.hebrewlearning.adaptive

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.jancoo.hebrewlearning.PlacementResult
import com.jancoo.hebrewlearning.PlacementSubmission
import com.jancoo.hebrewlearning.AdaptivePlacementResult
import com.jancoo.hebrewlearning.AdaptivePlacementSubmission

/** Local transactional history. Each receipt can be committed only once.
 * The earlier SharedPreferences prototype was never released to a device. */
internal class ProgressStore(context: Context) {
    private val helper = database(context.applicationContext)

    fun read(): List<Evidence> = helper.readableDatabase.query(
        "evidence", arrayOf("event"), null, null, null, null, "_id ASC"
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(requireNotNull(EvidenceCodec.decode(cursor.getString(0))) {
                "Invalid learning history"
            })
        }
    }

    /** The summary counts committed receipts, not transient UI selections. */
    fun readSession(session: String): List<Evidence> {
        require(session.matches(Regex("[a-fA-F0-9-]{36}")))
        return helper.readableDatabase.query("evidence", arrayOf("event"), "receipt LIKE ?",
            arrayOf(session + "-%"), null, null, "_id ASC").use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(requireNotNull(EvidenceCodec.decode(cursor.getString(0))) {
                    "Invalid learning history"
                })
            }
        }
    }

    fun appendOnce(receipt: String, event: Evidence): Boolean {
        require(receipt.matches(Regex("[a-zA-Z0-9_-]{1,80}")))
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            insertOnce(db, receipt, event)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return true
    }

    private fun insertOnce(db: SQLiteDatabase, receipt: String, event: Evidence) {
        val already = db.query("evidence", arrayOf("_id"), "receipt = ?", arrayOf(receipt),
            null, null, null).use { it.moveToFirst() }
        if (!already) {
            val values = ContentValues().apply {
                put("receipt", receipt)
                put("event", EvidenceCodec.encode(event))
            }
            db.insertOrThrow("evidence", null, values)
        }
    }

    /** Canonical completion record; preferences are only the UI cache. */
    fun readPlacementResult(): PlacementResult? = readPlacementResult(helper.readableDatabase)

    private fun readPlacementResult(db: SQLiteDatabase): PlacementResult? =
        db.query("placement_completion", arrayOf("level", "score", "band"), "id = 1",
            null, null, null, null).use { cursor ->
            if (cursor.moveToFirst()) PlacementResult(cursor.getInt(0), cursor.getInt(1), cursor.getInt(2)) else null
        }

    /** Entire quiz and completion marker are committed in one transaction.
     * Retrying after a crash cannot duplicate evidence or replace the first result. */
    fun completePlacement(submission: PlacementSubmission): PlacementResult {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val previous = readPlacementResult(db)
            if (previous != null) {
                db.setTransactionSuccessful()
                return previous
            }
            submission.evidence.forEachIndexed { index, event ->
                insertOnce(db, "placement-v1-" + index, event)
            }
            val result = submission.result
            val values = ContentValues().apply {
                put("id", 1)
                put("level", result.selectedLevel)
                put("score", result.correct)
                put("band", result.suggestedBand)
            }
            db.insertOrThrow("placement_completion", null, values)
            db.setTransactionSuccessful()
            return result
        } finally {
            db.endTransaction()
        }
    }

    /** v2 is separate from the legacy completion; all existing evidence remains intact. */
    fun readAdaptivePlacement(): AdaptivePlacementResult? = readAdaptivePlacement(helper.readableDatabase)

    private fun readAdaptivePlacement(db: SQLiteDatabase): AdaptivePlacementResult? =
        db.query("placement_v2", arrayOf("level", "score", "band", "confirmed", "answered"),
            "id = 1", null, null, null, null).use { cursor ->
            if (cursor.moveToFirst()) AdaptivePlacementResult(cursor.getInt(0), cursor.getInt(1),
                cursor.getInt(2), if (cursor.isNull(3)) null else cursor.getInt(3), cursor.getInt(4))
            else null
        }

    fun completeAdaptivePlacement(submission: AdaptivePlacementSubmission): AdaptivePlacementResult {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val previous = readAdaptivePlacement(db)
            if (previous != null) { db.setTransactionSuccessful(); return previous }
            submission.evidence.forEachIndexed { index, event -> insertOnce(db, "placement-v2-" + index, event) }
            val r = submission.result
            val values = ContentValues().apply {
                put("id", 1); put("level", r.selectedLevel); put("score", r.correct); put("band", r.suggestedBand)
                if (r.confirmedBand == null) putNull("confirmed") else put("confirmed", r.confirmedBand)
                put("answered", r.answered)
            }
            db.insertOrThrow("placement_v2", null, values)
            db.setTransactionSuccessful()
            return r
        } finally { db.endTransaction() }
    }

    /** v3 is independent of v2; old assessment and learning evidence are retained. */
    fun readCalibratedPlacement(): AdaptivePlacementResult? = readCalibratedPlacement(helper.readableDatabase)

    private fun readCalibratedPlacement(db: SQLiteDatabase): AdaptivePlacementResult? =
        db.query("placement_v3", arrayOf("level", "score", "band", "confirmed", "answered", "unknown"),
            "id = 1", null, null, null, null).use { cursor ->
            if (cursor.moveToFirst()) AdaptivePlacementResult(cursor.getInt(0), cursor.getInt(1),
                cursor.getInt(2), if (cursor.isNull(3)) null else cursor.getInt(3), cursor.getInt(4), cursor.getInt(5))
            else null
        }

    fun completeCalibratedPlacement(submission: AdaptivePlacementSubmission): AdaptivePlacementResult {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val previous = readCalibratedPlacement(db)
            if (previous != null) { db.setTransactionSuccessful(); return previous }
            submission.evidence.forEachIndexed { index, event -> insertOnce(db, "placement-v3-" + index, event) }
            val r = submission.result
            val values = ContentValues().apply {
                put("id", 1); put("level", r.selectedLevel); put("score", r.correct); put("band", r.suggestedBand)
                if (r.confirmedBand == null) putNull("confirmed") else put("confirmed", r.confirmedBand)
                put("answered", r.answered); put("unknown", r.unknown)
            }
            db.insertOrThrow("placement_v3", null, values)
            db.setTransactionSuccessful()
            return r
        } finally { db.endTransaction() }
    }

    private class Database(context: Context) : SQLiteOpenHelper(context, "heb_progress.db", null, 4) {
        private fun createPlacementTable(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE placement_completion (id INTEGER PRIMARY KEY CHECK(id = 1), level INTEGER NOT NULL CHECK(level BETWEEN 0 AND 6), score INTEGER NOT NULL CHECK(score BETWEEN 0 AND 5), band INTEGER NOT NULL CHECK(band BETWEEN 0 AND 6))")
        }
        private fun createAdaptivePlacementTable(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE placement_v2 (id INTEGER PRIMARY KEY CHECK(id = 1), level INTEGER NOT NULL CHECK(level BETWEEN 0 AND 5), score INTEGER NOT NULL CHECK(score BETWEEN 0 AND answered), band INTEGER NOT NULL CHECK(band BETWEEN 1 AND 6), confirmed INTEGER CHECK(confirmed IS NULL OR confirmed = band), answered INTEGER NOT NULL CHECK(answered IN (0,5,10,15)))")
        }
        private fun createCalibratedPlacementTable(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE placement_v3 (id INTEGER PRIMARY KEY CHECK(id = 1), level INTEGER NOT NULL CHECK(level BETWEEN 0 AND 5), score INTEGER NOT NULL CHECK(score BETWEEN 0 AND answered), band INTEGER NOT NULL CHECK(band BETWEEN 1 AND 6), confirmed INTEGER CHECK(confirmed IS NULL OR confirmed = band), answered INTEGER NOT NULL CHECK(answered IN (0,5,10,15,20,25,30)), unknown INTEGER NOT NULL CHECK(unknown BETWEEN 0 AND answered - score))")
        }
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE evidence (_id INTEGER PRIMARY KEY, receipt TEXT NOT NULL UNIQUE, event TEXT NOT NULL)")
            createPlacementTable(db)
            createAdaptivePlacementTable(db)
            createCalibratedPlacementTable(db)
        }
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            require(oldVersion in 1..3 && newVersion == 4) { "Unsupported progress migration" }
            if (oldVersion == 1) createPlacementTable(db)
            if (oldVersion < 3) createAdaptivePlacementTable(db)
            createCalibratedPlacementTable(db)
        }
    }

    private companion object {
        private var instance: Database? = null
        private var owner: Context? = null

        // A helper belongs to its application context. Robolectric can replace that
        // context in the same JVM; do not reuse an unrelated application's history.
        @Synchronized fun database(context: Context): Database {
            val current = instance
            if (current != null && owner === context) return current
            return Database(context).also {
                owner = context
                instance = it
            }
        }
    }
}
