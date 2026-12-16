package com.jancoo.hebrewlearning.asr;

import java.text.Normalizer;
import java.util.Collections;
import java.util.List;
import java.util.Set;

public final class AnswerAssessment {
    public enum Outcome { CORRECT, INCORRECT, RETRY }
    public enum Evidence { UNVERIFIED, VALIDATED }
    public enum SpokenOutcome { MATCH, UNCERTAIN, NO_SPEECH, TECHNICAL_FAILURE }

    public static final int MAX_SPOKEN_ATTEMPTS = 2;

    private AnswerAssessment() {}

    public static String normalize(String value) {
        String canonical = Normalizer.normalize(value, Normalizer.Form.NFKC);
        StringBuilder clean = new StringBuilder();
        canonical.codePoints()
                .filter(cp -> Character.getType(cp) != Character.FORMAT && !isHebrewMark(cp))
                .forEach(clean::appendCodePoint);
        int[] codePoints = clean.toString().codePoints().toArray();
        StringBuilder result = new StringBuilder();
        boolean boundary = false;
        for (int i = 0; i < codePoints.length; i++) {
            int cp = codePoints[i];
            if (Character.isLetterOrDigit(cp)) {
                if (boundary && result.length() > 0) result.append(' ');
                result.appendCodePoint(cp);
                boundary = false;
            } else if ((cp == '\u05F3' || cp == '\u02BC') && i > 0
                    && isHebrewLetter(codePoints[i - 1])) {
                result.append('\u05F3');
            } else if ((isGeresh(cp) || isGershayim(cp)) && i > 0 && i + 1 < codePoints.length
                    && isHebrewLetter(codePoints[i - 1]) && isHebrewLetter(codePoints[i + 1])) {
                result.append(isGeresh(cp) ? '\u05F3' : '\u05F4');
            } else {
                boundary = true;
            }
        }
        return result.toString();
    }

    public static boolean isHebrewAnswer(String normalized) {
        return normalized.codePoints().anyMatch(AnswerAssessment::isHebrewLetter)
                && normalized.codePoints().allMatch(cp -> isHebrewLetter(cp)
                || cp == ' ' || cp == '\u05F3' || cp == '\u05F4');
    }

    public static Outcome assess(Recognition.Result result, Set<String> approved,
                                 Evidence evidence, List<String> plausibleAlternatives) {
        if (evidence != Evidence.VALIDATED) return Outcome.RETRY;
        return compareTranscript(result, approved, plausibleAlternatives);
    }

    /** Checks transcript agreement without assigning a knowledge error. */
    public static Outcome matchTranscript(Recognition.Result result, Set<String> approved,
                                          List<String> plausibleAlternatives) {
        return compareTranscript(result, approved, plausibleAlternatives) == Outcome.CORRECT
                ? Outcome.CORRECT : Outcome.RETRY;
    }

    /** The installed decoder exposes no validated evidence for a mastery grade. */
    public static SpokenOutcome spokenOutcome(Recognition.Result result, Set<String> approved) {
        return switch (result.status) {
            case TRANSCRIPT -> matchTranscript(result, approved, Collections.emptyList()) == Outcome.CORRECT
                    ? SpokenOutcome.MATCH : SpokenOutcome.UNCERTAIN;
            case NO_SPEECH, MICROPHONE_SILENCE -> SpokenOutcome.NO_SPEECH;
            case MICROPHONE, MODEL_MISSING, MODEL_CORRUPT, ENGINE_ERROR, TIMEOUT ->
                    SpokenOutcome.TECHNICAL_FAILURE;
            default -> SpokenOutcome.UNCERTAIN;
        };
    }

    public static boolean canAttemptSpoken(int completedAttempts, SpokenOutcome outcome) {
        return completedAttempts < MAX_SPOKEN_ATTEMPTS && outcome != SpokenOutcome.MATCH;
    }

    private static Outcome compareTranscript(Recognition.Result result, Set<String> approved,
                                             List<String> plausibleAlternatives) {
        if (result.status != Recognition.Status.TRANSCRIPT) return Outcome.RETRY;
        String top = normalize(result.text);
        if (!isHebrewAnswer(top)) return Outcome.RETRY;
        for (String alternative : plausibleAlternatives) {
            String normalized = normalize(alternative);
            if (!normalized.isEmpty() && !top.equals(normalized)) return Outcome.RETRY;
        }
        boolean hasApprovedAnswer = false;
        for (String answer : approved) {
            String normalized = normalize(answer);
            if (!isHebrewAnswer(normalized)) continue;
            hasApprovedAnswer = true;
            if (normalized.equals(top)) return Outcome.CORRECT;
        }
        return hasApprovedAnswer ? Outcome.INCORRECT : Outcome.RETRY;
    }

    private static boolean isHebrewLetter(int cp) {
        return cp >= 0x05D0 && cp <= 0x05EA || cp >= 0x05EF && cp <= 0x05F2;
    }

    private static boolean isHebrewMark(int cp) {
        return cp >= 0x0591 && cp <= 0x05BD || cp == 0x05BF || cp == 0x05C1
                || cp == 0x05C2 || cp == 0x05C4 || cp == 0x05C5 || cp == 0x05C7;
    }

    private static boolean isGeresh(int cp) {
        return cp == '\u05F3' || cp == '\'' || cp == '\u2018' || cp == '\u2019'
                || cp == '\u02BC';
    }

    private static boolean isGershayim(int cp) {
        return cp == '\u05F4' || cp == '"' || cp == '\u201C' || cp == '\u201D';
    }
}
