package com.jancoo.hebrewlearning.adaptive

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.jancoo.hebrewlearning.PlacementSubmission
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PersistenceRegressionTest {
    @Test fun migratesRealDatabaseRollsBackFailedPlacementAndRestoresSharedLevel() {
        val context = RuntimeEnvironment.getApplication().applicationContext
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        prefs.edit().clear().putInt("placement_band", 2).commit()
        context.deleteDatabase("heb_progress.db")
        val original = Evidence("he-001", Skill.RECOGNITION, Prompt.TEXT_CHOICE, 1, Outcome.CORRECT)
        context.openOrCreateDatabase("heb_progress.db", Context.MODE_PRIVATE, null).use { db ->
            db.execSQL("CREATE TABLE evidence (_id INTEGER PRIMARY KEY, receipt TEXT NOT NULL UNIQUE, event TEXT NOT NULL)")
            db.execSQL("INSERT INTO evidence(receipt,event) VALUES(?,?)", arrayOf("legacy", EvidenceCodec.encode(original)))
            db.version = 1
        }
        val store = ProgressStore(context)
        assertEquals(listOf(original), store.read())
        assertNull(store.readPlacementResult())
        val submission = PlacementSubmission.fromResults(2, intArrayOf(2, 3, 4, 5, 6), intArrayOf(1, 0, 1, 0, 1), 100)
        context.openOrCreateDatabase("heb_progress.db", Context.MODE_PRIVATE, null).use { db ->
            db.execSQL("CREATE TRIGGER fail_placement BEFORE INSERT ON placement_completion BEGIN SELECT RAISE(ABORT,'injected failure'); END")
        }
        assertTrue(runCatching { store.completePlacement(submission) }.isFailure)
        assertNull(store.readPlacementResult())
        assertEquals(listOf(original), store.read())
        context.openOrCreateDatabase("heb_progress.db", Context.MODE_PRIVATE, null).use { db ->
            db.execSQL("DROP TRIGGER fail_placement")
        }
        assertEquals(submission.result, store.completePlacement(submission))
        assertEquals(submission.result, ProgressStore(context).completePlacement(submission))
        assertEquals(listOf(original) + submission.evidence, ProgressStore(context).read())
        val session = "12345678-1234-1234-1234-123456789abc"
        val event = Evidence("he-007", Skill.RECALL, Prompt.RUSSIAN_TO_HEBREW, 200, Outcome.TECHNICAL_RETRY)
        repeat(3) { assertTrue(store.appendOnce(session + "-0", event)) }
        assertEquals(listOf(event), store.readSession(session))
        assertEquals(7, store.read().size)

        val bands = (1..20).associate { "he-" + it.toString().padStart(3, '0') to 3 }
        val first = SharedDifficultyStore(context).load(bands)
        val target = if (first.band < 6) first.band + 1 else first.band - 1
        val adjusted = SharedDifficultyStore(context).manual(bands, target)
        assertEquals(target, adjusted.band)
        assertEquals(7, adjusted.since)
        assertEquals(adjusted, SharedDifficultyStore(context).load(bands))
        assertEquals(adjusted, SharedDifficultyStore(context).afterAssessment(bands, store.read()))
        assertEquals(7, store.read().size)
    }
}
