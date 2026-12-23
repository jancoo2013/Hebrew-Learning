package com.jancoo.hebrewlearning.adaptive

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.jancoo.hebrewlearning.PlacementSubmission
import com.jancoo.hebrewlearning.AdaptivePlacementSubmission
import com.jancoo.hebrewlearning.AdaptivePlacement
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

        // A v2 result can be stored alongside a legacy completion, atomically.
        val ids = ((351..355) + (401..405)).toIntArray()
        val newBands = ids.associate { AdaptivePlacement.wordId(it) to if (it < 400) 4 else 5 }
        val v2 = AdaptivePlacementSubmission.fromResults(2, ids,
            IntArray(10) { if (it < 5) 1 else 0 }, newBands, newBands.keys, 300)
        val before = store.read()
        assertNull(store.readAdaptivePlacement())
        context.openOrCreateDatabase("heb_progress.db", Context.MODE_PRIVATE, null).use { db ->
            assertEquals(4, db.version)
            db.execSQL("CREATE TRIGGER fail_placement_v2 BEFORE INSERT ON placement_v2 BEGIN SELECT RAISE(ABORT,'injected failure'); END")
        }
        assertTrue(runCatching { store.completeAdaptivePlacement(v2) }.isFailure)
        assertNull(store.readAdaptivePlacement())
        assertEquals(before, store.read())
        context.openOrCreateDatabase("heb_progress.db", Context.MODE_PRIVATE, null).use { db ->
            db.execSQL("DROP TRIGGER fail_placement_v2")
        }
        assertEquals(v2.result, store.completeAdaptivePlacement(v2))
        assertEquals(v2.result, ProgressStore(context).completeAdaptivePlacement(v2))
        assertEquals(v2.result, store.readAdaptivePlacement())
        assertEquals(submission.result, store.readPlacementResult())
        assertEquals(before + v2.evidence, store.read())
        assertEquals(17, store.read().size)
        val calibratedIds = (21..30).toList().toIntArray()
        val calibratedBands = calibratedIds.associate { AdaptivePlacement.wordId(it) to (if (it <= 25) listOf(1, 2, 2, 3, 3)[it - 21] else 2) }
        val calibrated = AdaptivePlacementSubmission.calibrated(2, calibratedIds, intArrayOf(1,0,2,0,1, 1,1,1,1,0),
            calibratedBands, calibratedBands.keys, 400)
        assertNull(store.readCalibratedPlacement())
        val oldHistory = store.read()
        context.openOrCreateDatabase("heb_progress.db", Context.MODE_PRIVATE, null).use { db ->
            db.execSQL("CREATE TRIGGER fail_placement_v3 BEFORE INSERT ON placement_v3 BEGIN SELECT RAISE(ABORT,'injected failure'); END")
        }
        assertTrue(runCatching { store.completeCalibratedPlacement(calibrated) }.isFailure)
        assertNull(store.readCalibratedPlacement())
        assertEquals(oldHistory, store.read())
        context.openOrCreateDatabase("heb_progress.db", Context.MODE_PRIVATE, null).use { db ->
            db.execSQL("DROP TRIGGER fail_placement_v3")
        }
        repeat(2) { assertEquals(calibrated.result, store.completeCalibratedPlacement(calibrated)) }
        assertEquals(calibrated.result, store.readCalibratedPlacement())
        assertEquals(oldHistory + calibrated.evidence, store.read())
        assertEquals(v2.result, store.readAdaptivePlacement())
    }
}
