package com.jancoo.hebrewlearning.asr;

import android.content.Context;
import android.os.Debug;
import android.os.Handler;
import android.os.Looper;
import java.io.IOException;
import java.io.BufferedInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

public final class RecognitionSession {
    private static final ExecutorService MODEL_WORKER = Executors.newSingleThreadExecutor(
            task -> new Thread(task, "hebrew-recognition"));
    private static final ScheduledExecutorService SAMPLER = Executors.newSingleThreadScheduledExecutor(
            task -> new Thread(task, "hebrew-memory"));

    public static final class Load {
        public final Recognition.Status failure;
        public final String configuration;
        public final long elapsedMs;
        public final long initialPssKb;
        public final long peakPssKb;
        public final long steadyPssKb;
        public final String detail;

        Load(Recognition.Status failure, String configuration, long elapsedMs,
             Memory memory, String detail) {
            this.failure = failure;
            this.configuration = configuration;
            this.elapsedMs = elapsedMs;
            this.initialPssKb = memory.initial;
            this.steadyPssKb = Debug.getPss();
            this.peakPssKb = Math.max(memory.peak.get(), steadyPssKb);
            this.detail = detail;
        }
    }

    public static final class Trial {
        public final Recognition.Result result;
        public final long elapsedMs;
        public final boolean manualEndpoint;
        public final long peakPssKb;
        public final long steadyPssKb;
        public final String detail;

        Trial(Recognition.Result result, Microphone microphone, long endpointMs,
              Memory memory, String detail) {
            this.result = result;
            this.elapsedMs = endpointMs;
            this.manualEndpoint = microphone != null && microphone.manualEnd;
            this.steadyPssKb = Debug.getPss();
            this.peakPssKb = Math.max(memory.peak.get(), steadyPssKb);
            this.detail = detail;
        }
    }

    private static final class Memory implements AutoCloseable {
        final long initial = Debug.getPss();
        final AtomicLong peak = new AtomicLong(initial);
        final ScheduledFuture<?> samples = SAMPLER.scheduleWithFixedDelay(
                () -> peak.accumulateAndGet(Debug.getPss(), Math::max),
                250, 250, TimeUnit.MILLISECONDS);

        @Override public void close() {
            samples.cancel(false);
        }
    }

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Recognition.Control active;
    private Recognition.Backend backend;

    public RecognitionSession(Context context) {
        this.context = context.getApplicationContext();
    }

    /** Control methods and callbacks are main-thread only. */
    public void load(Recognition.Kind kind, Consumer<Load> callback) {
        Recognition.Control control = replaceOperation();
        MODEL_WORKER.execute(() -> {
            releaseBackend();
            if (control.cancelled()) return;
            long start = System.nanoTime();
            control.deadline(start + TimeUnit.SECONDS.toNanos(45));
            Recognition.Status failure = null;
            String configuration = "";
            String detail = "";
            try (Memory memory = new Memory()) {
                try {
                    EmbeddedModels models = new EmbeddedModels(context);
                    configuration = models.describe(kind);
                    if (kind == Recognition.Kind.WHISPER) {
                        backend = new WhisperBackend(models.verifyWhisper(control));
                    } else {
                        backend = new ZipformerBackend(models.zipformerDirectory(control));
                    }
                } catch (EmbeddedModels.Unavailable unavailable) {
                    failure = unavailable.status;
                } catch (IOException | RuntimeException | LinkageError error) {
                    failure = Recognition.Status.ENGINE_ERROR;
                    detail = error.toString();
                }
                if (control.expired()) failure = Recognition.Status.TIMEOUT;
                long elapsed = millisSince(start);
                if (failure != null || control.cancelled()) releaseBackend();
                Load result = new Load(failure, configuration, elapsed, memory, detail);
                deliver(control, callback, result);
            }
        });
    }

    public void record(Runnable ready, Runnable endpoint, IntConsumer level, Consumer<Trial> callback) {
        Recognition.Control control = replaceOperation();
        MODEL_WORKER.execute(() -> {
            if (control.cancelled()) return;
            try (Memory memory = new Memory()) {
                Trial trial = runTrial(control, ready, endpoint, level, memory);
                deliver(control, callback, trial);
            }
        });
    }

    public void selfTest(Consumer<List<String>> callback) {
        Recognition.Control control = replaceOperation();
        MODEL_WORKER.execute(() -> {
            if (control.cancelled()) return;
            List<String> results = new ArrayList<>();
            if (backend instanceof ZipformerBackend) {
                results.add(runFixture("adish", "אדיש", control));
                if (!control.cancelled()) results.add(runFixture("tov", "טוב", control));
                if (!control.cancelled()) results.add(runFixture("astronaut", "טייס חלל", control));
            } else {
                results.add("SELF_TEST | ENGINE_ERROR | Zipformer2 unavailable");
            }
            deliver(control, callback, results);
        });
    }

    private String runFixture(String name, String expected, Recognition.Control control) {
        control.deadline(System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(Microphone.FINALIZE_MS));
        String label = "SELF_TEST | " + name + " | expected=" + expected;
        PcmMetrics metrics = new PcmMetrics();
        DecoderInput decoder = null;
        try (Recognition.Utterance utterance = backend.begin(control);
             InputStream pcm = new BufferedInputStream(context.getAssets().open("self-test/" + name + ".pcm"))) {
            decoder = new DecoderInput(utterance, control, true);
            Recognition.Result result = OfflineSpeechFixture.decode(pcm, decoder, metrics, control);
            boolean match = result.status == Recognition.Status.TRANSCRIPT
                    && AnswerAssessment.normalize(result.text).equals(AnswerAssessment.normalize(expected));
            return label + " | " + (match ? "PASS" : "FAIL") + " | " + result.status
                    + " | top=" + result.text + " | " + metrics.describe(Recognition.SAMPLE_RATE)
                    + " | " + decoder.describe();
        } catch (IOException | RuntimeException | LinkageError error) {
            return label + " | FAIL | ENGINE_ERROR | " + error
                    + " | " + metrics.describe(Recognition.SAMPLE_RATE)
                    + (decoder == null ? "" : " | " + decoder.describe());
        }
    }

    public void stopRecording() {
        if (active != null) active.stop();
    }

    public void cancelAttempt() {
        if (active != null) active.cancel();
        active = null;
    }

    public void unload() {
        cancelAttempt();
        MODEL_WORKER.execute(this::releaseBackend);
    }

    private Recognition.Control replaceOperation() {
        if (active != null) active.cancel();
        active = new Recognition.Control();
        return active;
    }

    private void releaseBackend() {
        if (backend != null) {
            backend.close();
            backend = null;
        }
    }

    private Trial runTrial(Recognition.Control control, Runnable ready, Runnable endpoint, IntConsumer level, Memory memory) {
        if (backend == null) return new Trial(
                Recognition.Result.failure(Recognition.Status.MODEL_MISSING), null, -1, memory, "");
        Recognition.Result result;
        String detail = "";
        long elapsed = -1;
        Microphone microphone = null;
        DecoderInput decoder = null;
        try (Recognition.Utterance utterance = backend.begin(control)) {
            decoder = new DecoderInput(utterance, control, backend instanceof ZipformerBackend);
            try (Microphone capture = new Microphone(control,
                    () -> deliver(control, ignored -> ready.run(), null),
                    () -> deliver(control, ignored -> endpoint.run(), null),
                    value -> deliver(control, level::accept, value))) {
                microphone = capture;
                while (!control.cancelled() && !control.expired() && !capture.drained()) {
                    Microphone.Frame frame = capture.poll();
                    if (frame != null) {
                        try {
                            decoder.accept(frame.samples, frame.count);
                        } finally {
                            Arrays.fill(frame.samples, (short) 0);
                        }
                    }
                }
                if (!capture.failure.isEmpty()) {
                    result = Recognition.Result.failure(Recognition.Status.MICROPHONE);
                    detail = capture.failure;
                } else {
                    result = decoder.finish(capture.metrics);
                }
                if (capture.endNanos != 0) elapsed = millisSince(capture.endNanos);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            result = Recognition.Result.failure(Recognition.Status.CANCELLED);
        } catch (IOException | RuntimeException | LinkageError error) {
            result = Recognition.Result.failure(Recognition.Status.ENGINE_ERROR);
            detail = error.toString();
        }
        if (control.cancelled()) result = Recognition.Result.failure(Recognition.Status.CANCELLED);
        else if (control.expired()) result = Recognition.Result.failure(Recognition.Status.TIMEOUT);
        String metrics = microphone == null ? "" : microphone.describe();
        if (decoder != null) metrics += " | " + decoder.describe();
        if (!detail.isEmpty()) metrics += " | " + detail;
        return new Trial(result, microphone, elapsed, memory, metrics);
    }

    private <T> void deliver(Recognition.Control control, Consumer<T> callback, T result) {
        main.post(() -> {
            if (active == control && !control.cancelled()) callback.accept(result);
        });
    }

    private static long millisSince(long nanos) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - nanos);
    }

}
