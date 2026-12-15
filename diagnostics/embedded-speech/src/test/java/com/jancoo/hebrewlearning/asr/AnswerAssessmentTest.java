package com.jancoo.hebrewlearning.asr;

import static com.jancoo.hebrewlearning.asr.AnswerAssessment.Evidence.UNVERIFIED;
import static com.jancoo.hebrewlearning.asr.AnswerAssessment.Evidence.VALIDATED;
import static com.jancoo.hebrewlearning.asr.AnswerAssessment.Outcome.*;
import static org.junit.Assert.assertEquals;

import java.util.List;
import java.util.Set;
import org.junit.Test;

public class AnswerAssessmentTest {
    @Test public void niqqudPresentationFormsAndControls() {
        assertEquals("שלום עולם", AnswerAssessment.normalize("\u200F\uFB2Aָלוֹם\u200B\u05BEעוֹלָם!"));
    }

    @Test public void quotesOnlySurviveInsideHebrewWords() {
        assertEquals("ג׳אז צה״ל",
                AnswerAssessment.normalize("“ג’אז”\u00A0 צה”ל"));
    }

    @Test public void punctuationCreatesBoundariesAndFinalLettersRemain() {
        assertEquals("ים ילד אב גד", AnswerAssessment.normalize("ים,ילד/אב־גד"));
        assertEquals("", AnswerAssessment.normalize("?!…"));
    }

    @Test public void onlyFullApprovedSequencesMatch() {
        assertEquals(CORRECT, assess("אמא", Set.of("אִמָּא", "אמא"), List.of()));
        assertEquals(INCORRECT, assess("אני בבית היום", Set.of("אני בבית"), List.of()));
        assertEquals(INCORRECT, assess("בבית אני", Set.of("אני בבית"), List.of()));
        assertEquals(INCORRECT, assess("בת", Set.of("בית"), List.of()));
    }

    @Test public void competingAlternativeNeverPromotesAnAnswer() {
        assertEquals(RETRY, assess("בת", Set.of("בית"), List.of("בית")));
        assertEquals(CORRECT, assess("בית", Set.of("בית"), List.of("בַּיִת")));
        assertEquals(RETRY, assess("בית", Set.of("בית"), List.of("בת")));
    }

    @Test public void unvalidatedEmptyOrTechnicalResultsRetry() {
        assertEquals(RETRY, AnswerAssessment.assess(transcript("בית"), Set.of("בית"),
                UNVERIFIED, List.of()));
        assertEquals(RETRY, assess("", Set.of("בית"), List.of()));
        assertEquals(RETRY, assess("hello בית", Set.of("בית"), List.of()));
        assertEquals(RETRY, assess("בית", Set.of(), List.of()));
        for (Recognition.Status status : Recognition.Status.values()) {
            if (status == Recognition.Status.TRANSCRIPT) continue;
            assertEquals(RETRY, AnswerAssessment.assess(
                    new Recognition.Result(status, "בית"), Set.of("בית"), VALIDATED, List.of()));
        }
    }

    private static Recognition.Result transcript(String text) {
        return new Recognition.Result(Recognition.Status.TRANSCRIPT, text);
    }

    private static AnswerAssessment.Outcome assess(String text, Set<String> accepted,
                                                    List<String> alternatives) {
        return AnswerAssessment.assess(transcript(text), accepted, VALIDATED, alternatives);
    }
}
