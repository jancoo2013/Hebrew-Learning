package com.jancoo.hebrewlearning.asr;

import static com.jancoo.hebrewlearning.asr.AnswerAssessment.Outcome.CORRECT;
import static com.jancoo.hebrewlearning.asr.AnswerAssessment.Outcome.RETRY;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.Test;

public class TranscriptMatchTest {
    @Test public void normalizesAndMatchesTheWholeApprovedAnswer() {
        Set<String> approved = Set.of("שָׁלוֹם עוֹלָם");
        assertEquals(CORRECT, match("\u200f\uFB2Aָלוֹם־עוֹלָם! ", approved));
        assertEquals(CORRECT, match("שלום\u00a0עולם", approved));
        assertEquals(RETRY, match("שלום", approved));
        assertEquals(RETRY, match("עולם שלום", approved));
        assertEquals(RETRY, match("שלום עולם היום", approved));
        assertEquals(RETRY, match("שלם עולם", approved));
        assertEquals(RETRY, match("צ׳", Set.of("צ")));
    }

    @Test public void emptyUnreliableAndAmbiguousRecognitionRequestRetry() {
        Set<String> approved = Set.of("בית");
        assertEquals(RETRY, match("", approved));
        assertEquals(RETRY, match("hello בית", approved));
        for (Recognition.Status status : Recognition.Status.values()) {
            if (status == Recognition.Status.TRANSCRIPT) continue;
            assertEquals(RETRY, AnswerAssessment.matchTranscript(
                    new Recognition.Result(status, "בית"), approved, List.of()));
        }
        Recognition.Result transcript = new Recognition.Result(Recognition.Status.TRANSCRIPT, "בית");
        assertEquals(RETRY, AnswerAssessment.matchTranscript(transcript, approved, List.of("בת")));
        assertEquals(CORRECT, AnswerAssessment.matchTranscript(transcript, approved, List.of("בַּיִת")));
        assertEquals(RETRY, AnswerAssessment.assess(
                transcript, approved, AnswerAssessment.Evidence.UNVERIFIED, List.of()));
    }

    @Test public void productionDistinguishesMatchUncertaintySilenceAndTechnicalFailure() {
        Set<String> approved = Set.of("בית", "מִשְׁכָּן");
        assertEquals(AnswerAssessment.SpokenOutcome.MATCH, spoken(Recognition.Status.TRANSCRIPT, "משכן", approved));
        assertEquals(AnswerAssessment.SpokenOutcome.UNCERTAIN, spoken(Recognition.Status.TRANSCRIPT, "בת", approved));
        assertEquals(AnswerAssessment.SpokenOutcome.UNCERTAIN, spoken(Recognition.Status.EMPTY_DECODER_OUTPUT, "", approved));
        assertEquals(AnswerAssessment.SpokenOutcome.NO_SPEECH, spoken(Recognition.Status.NO_SPEECH, "", approved));
        assertEquals(AnswerAssessment.SpokenOutcome.NO_SPEECH, spoken(Recognition.Status.MICROPHONE_SILENCE, "", approved));
        assertEquals(AnswerAssessment.SpokenOutcome.TECHNICAL_FAILURE, spoken(Recognition.Status.TIMEOUT, "", approved));
        assertEquals(AnswerAssessment.SpokenOutcome.TECHNICAL_FAILURE, spoken(Recognition.Status.MICROPHONE, "", approved));
    }

    @Test public void unverifiedMismatchCarriesNoPenaltyAndRetryHasABudget() {
        Recognition.Result apparentMismatch = new Recognition.Result(Recognition.Status.TRANSCRIPT, "בת");
        Set<String> approved = Set.of("בית");
        assertEquals(RETRY, AnswerAssessment.assess(
                apparentMismatch, approved, AnswerAssessment.Evidence.UNVERIFIED, List.of()));
        assertEquals(AnswerAssessment.Outcome.INCORRECT, AnswerAssessment.assess(
                apparentMismatch, approved, AnswerAssessment.Evidence.VALIDATED, List.of()));
        AnswerAssessment.SpokenOutcome uncertain = AnswerAssessment.spokenOutcome(apparentMismatch, approved);
        assertTrue(AnswerAssessment.canAttemptSpoken(1, uncertain));
        assertFalse(AnswerAssessment.canAttemptSpoken(2, uncertain));
        assertFalse(AnswerAssessment.canAttemptSpoken(1, AnswerAssessment.SpokenOutcome.MATCH));
    }

    private static AnswerAssessment.SpokenOutcome spoken(Recognition.Status status, String text, Set<String> approved) {
        return AnswerAssessment.spokenOutcome(new Recognition.Result(status, text), approved);
    }

    private static AnswerAssessment.Outcome match(String text, Set<String> approved) {
        return AnswerAssessment.matchTranscript(
                new Recognition.Result(Recognition.Status.TRANSCRIPT, text), approved, List.of());
    }
}
