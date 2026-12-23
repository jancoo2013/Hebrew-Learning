package com.jancoo.hebrewlearning

import com.jancoo.hebrewlearning.adaptive.Outcome
import com.jancoo.hebrewlearning.asr.Recognition
import org.junit.Assert.*
import org.junit.Test

class RecallAttemptOutcomeTest {
    private val approved = setOf("בית", "בַּיִת")

    @Test fun firstCompletedRecordingDeterminesResult() {
        assertEquals(Outcome.ASR_MATCH, recallAttemptOutcome(Recognition.Result(Recognition.Status.TRANSCRIPT, "בית"), approved))
        assertEquals(Outcome.INCORRECT, recallAttemptOutcome(Recognition.Result(Recognition.Status.TRANSCRIPT, "בת"), approved))
        assertEquals(Outcome.TECHNICAL_RETRY, recallAttemptOutcome(Recognition.Result(Recognition.Status.EMPTY_DECODER_OUTPUT, ""), approved))
        assertEquals(Outcome.TECHNICAL_RETRY, recallAttemptOutcome(Recognition.Result(Recognition.Status.NO_SPEECH, ""), approved))
        assertEquals(Outcome.TECHNICAL_RETRY, recallAttemptOutcome(null, approved))
    }
}
