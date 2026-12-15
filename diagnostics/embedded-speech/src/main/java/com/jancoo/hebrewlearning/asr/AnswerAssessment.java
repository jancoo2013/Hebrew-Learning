package com.jancoo.hebrewlearning.asr;

import java.text.Normalizer;
import java.util.List;
import java.util.Set;

public final class AnswerAssessment {
    public enum Outcome { CORRECT, INCORRECT, RETRY }
    public enum Evidence { UNVERIFIED, VALIDATED }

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
        if (result.status != Recognition.Status.TRANSCRIPT || evidence != Evidence.VALIDATED) {
            return Outcome.RETRY;
        }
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
