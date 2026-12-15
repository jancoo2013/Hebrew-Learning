package com.jancoo.hebrewlearning.embedded;

import android.content.Context;
import android.os.Build;
import com.jancoo.hebrewlearning.asr.AnswerAssessment;
import com.jancoo.hebrewlearning.asr.Recognition;
import com.jancoo.hebrewlearning.asr.RecognitionSession;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

final class GuidedReport {
    static final int ROUNDS = 3;
    private static final GuidedReport INSTANCE = new GuidedReport();

    private final List<Fixture> fixtures = new ArrayList<>();
    private final List<String> events = new ArrayList<>();
    private final List<Entry> attempts = new ArrayList<>();
    private final Map<Recognition.Kind, Integer> steps = new EnumMap<>(Recognition.Kind.class);

    static final class Fixture {
        final String id;
        final String vocabulary;
        final String cue;
        final String approved;
        final String spoken;

        Fixture(String[] fields) {
            id = fields[0];
            vocabulary = fields[1];
            cue = fields[2];
            approved = fields[3];
            spoken = fields[4];
        }
    }

    private static final class Entry {
        final Recognition.Kind kind;
        final Fixture fixture;
        final RecognitionSession.Trial trial;
        final AnswerAssessment.Outcome outcome;

        Entry(Recognition.Kind kind, Fixture fixture, RecognitionSession.Trial trial) {
            this.kind = kind;
            this.fixture = fixture;
            this.trial = trial;
            outcome = AnswerAssessment.assess(trial.result, Collections.singleton(fixture.approved),
                    AnswerAssessment.Evidence.UNVERIFIED, Collections.emptyList());
        }
    }

    static GuidedReport get(Context context) throws IOException {
        if (INSTANCE.fixtures.isEmpty()) {
            List<Fixture> loaded = new ArrayList<>();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    context.getAssets().open("heb07a-fixtures.tsv"), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) loaded.add(new Fixture(line.split("\\t", -1)));
            }
            INSTANCE.fixtures.addAll(loaded);
        }
        return INSTANCE;
    }

    int step(Recognition.Kind kind) { return steps.getOrDefault(kind, 0); }
    int total() { return fixtures.size() * ROUNDS; }

    Fixture current(Recognition.Kind kind) {
        int step = step(kind);
        return step < total() ? fixtures.get(step % fixtures.size()) : null;
    }

    int round(Recognition.Kind kind) {
        return step(kind) / fixtures.size() + 1;
    }

    void model(Recognition.Kind kind, RecognitionSession.Load load) {
        events.add("LOAD | " + kind + " | " + load.configuration + " | "
                + (load.failure == null ? "READY" : load.failure)
                + " | ms=" + load.elapsedMs + " | PSS KiB initial/peak sampled/steady="
                + load.initialPssKb + "/" + load.peakPssKb + "/" + load.steadyPssKb
                + " | " + load.detail);
    }

    void trial(Recognition.Kind kind, Fixture fixture, RecognitionSession.Trial trial) {
        int round = round(kind);
        Entry entry = fixture == null ? null : new Entry(kind, fixture, trial);
        if (entry != null) {
            attempts.add(entry);
            steps.put(kind, step(kind) + 1);
        }
        events.add("TRIAL | " + kind + (fixture == null ? " | free" : " | "
                + fixture.id + " | " + fixture.vocabulary + " | round=" + round
                + " | planned=" + fixture.spoken + " | approved=" + fixture.approved
                + " | assessment=" + entry.outcome)
                + " | " + trial.result.status + " | top=" + trial.result.text.replace('\n', ' ')
                + " | stop-to-final ms=" + trial.elapsedMs
                + " | endpoint=" + (trial.elapsedMs < 0 ? "absent" :
                    trial.manualEndpoint ? "manual" : trial.silenceEndpoint ? "silence-3s" : "capture-limit")
                + " | PSS KiB peak sampled/steady=" + trial.peakPssKb + "/" + trial.steadyPssKb
                + " | " + trial.detail);
    }

    void event(String event) { events.add(event); }

    String format(Context context, List<Recognition.Kind> engines) {
        StringBuilder text = new StringBuilder("HEB-07E | диагностика распознавания\n");
        text.append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append(" | Android ")
                .append(Build.VERSION.RELEASE).append(" | SDK ").append(Build.VERSION.SDK_INT)
                .append(" | ").append(Build.DISPLAY).append(" | ABI ")
                .append(String.join(",", Build.SUPPORTED_ABIS)).append('\n');
        text.append("APK bytes=").append(new File(context.getApplicationInfo().sourceDir).length())
                .append("\nPSS sampled every ~250 ms. Planned utterances come from HEB-07A; confirm ")
                .append("that they were actually spoken. No calibrated learning judgments. ")
                .append("Endpoint is the recording stop, not a speech boundary.\n");
        for (Recognition.Kind kind : engines) summary(text, kind);
        for (String event : events) text.append(event).append('\n');
        return text.toString();
    }

    private void summary(StringBuilder text, Recognition.Kind kind) {
        int[] trials = new int[5];
        int[] rawMatches = new int[5];
        int[] rawMatchesTarget = new int[5];
        int[] correct = new int[5];
        int[] incorrect = new int[5];
        int[] retry = new int[5];
        int timedOut = 0;
        int manualMissing = 0;
        int manualOverTwoSeconds = 0;
        List<Long> manualMs = new ArrayList<>();
        for (Entry entry : attempts) {
            if (entry.kind != kind) continue;
            Fixture f = entry.fixture;
            int group = f.id.startsWith("W") ? 0 : f.id.startsWith("P") ? 1
                    : f.id.startsWith("X") ? 2 : f.spoken.isEmpty() ? 3 : 4;
            trials[group]++;
            String raw = AnswerAssessment.normalize(entry.trial.result.text);
            if (!f.spoken.isEmpty() && raw.equals(AnswerAssessment.normalize(f.spoken))) rawMatches[group]++;
            if (raw.equals(AnswerAssessment.normalize(f.approved))) rawMatchesTarget[group]++;
            switch (entry.outcome) {
                case CORRECT: correct[group]++; break;
                case INCORRECT: incorrect[group]++; break;
                case RETRY: retry[group]++; break;
            }
            if (entry.trial.result.status == Recognition.Status.TIMEOUT) timedOut++;
            if (group > 2) continue;
            if (entry.trial.manualEndpoint && entry.trial.elapsedMs >= 0) {
                manualMs.add(entry.trial.elapsedMs);
                if (entry.trial.elapsedMs > 2000) manualOverTwoSeconds++;
            } else {
                manualMissing++;
            }
        }
        String[] groups = {"words", "phrases", "wrong", "no answer", "speech in noise"};
        text.append('\n').append(kind).append(" | guided ").append(step(kind)).append('/')
                .append(total()).append('\n');
        for (int i = 0; i < groups.length; i++) {
            text.append(groups[i]).append(" | n=").append(trials[i])
                    .append(" | raw top-1 planned=").append(i == 3 ? "n/a" : rawMatches[i])
                    .append(" | raw top-1 approved=").append(rawMatchesTarget[i])
                    .append(" | CORRECT/INCORRECT/RETRY=").append(correct[i]).append('/')
                    .append(incorrect[i]).append('/').append(retry[i]).append('\n');
        }
        manualMs.sort(Long::compare);
        text.append("Manual endpoint W/P/X | n=").append(manualMs.size())
                .append(" | missing=").append(manualMissing)
                .append(" | p50/p95 ms=").append(percentile(manualMs, 0.50)).append('/')
                .append(percentile(manualMs, 0.95)).append(" | >2 s=").append(manualOverTwoSeconds)
                .append(" | timeouts all groups=").append(timedOut).append('\n');
    }

    private static long percentile(List<Long> values, double percentile) {
        return values.isEmpty() ? -1 : values.get((int) Math.ceil(values.size() * percentile) - 1);
    }
}
