package com.jancoo.hebrewlearning.adaptive

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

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
            val already = db.query("evidence", arrayOf("_id"), "receipt = ?", arrayOf(receipt),
                null, null, null).use { it.moveToFirst() }
            if (!already) {
                val values = ContentValues().apply {
                    put("receipt", receipt)
                    put("event", EvidenceCodec.encode(event))
                }
                db.insertOrThrow("evidence", null, values)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return true
    }

    private class Database(context: Context) : SQLiteOpenHelper(context, "heb_progress.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE evidence (_id INTEGER PRIMARY KEY, receipt TEXT NOT NULL UNIQUE, event TEXT NOT NULL)")
        }
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            error("No progress migration from " + oldVersion + " to " + newVersion)
        }
    }

    private companion object {
        private var instance: Database? = null
        @Synchronized fun database(context: Context): Database =
            instance ?: Database(context).also { instance = it }
    }
}
