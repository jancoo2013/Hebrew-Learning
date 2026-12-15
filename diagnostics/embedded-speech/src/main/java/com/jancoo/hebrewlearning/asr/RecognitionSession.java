package com.jancoo.hebrewlearning.asr;

import android.content.Context;
import android.os.Debug;
import android.os.Handler;
import android.os.Looper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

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

    public void record(Runnable ready, Runnable endpoint, Consumer<Trial> callback) {
        Recognition.Control control = replaceOperation();
        MODEL_WORKER.execute(() -> {
            if (control.cancelled()) return;
            try (Memory memory = new Memory()) {
                Trial trial = runTrial(control, ready, endpoint, memory);
                deliver(control, callback, trial);
            }
        });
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

    private Trial runTrial(Recognition.Control control, Runnable ready, Runnable endpoint, Memory memory) {
        if (backend == null) return new Trial(
                Recognition.Result.failure(Recognition.Status.MODEL_MISSING), null, -1, memory, "");
        Recognition.Result result;
        String detail = "";
        long elapsed = -1;
        Microphone microphone = null;
        try (Recognition.Utterance utterance = backend.begin(control)) {
            try (Microphone capture = new Microphone(control,
                    () -> deliver(control, ignored -> ready.run(), null),
                    () -> deliver(control, ignored -> endpoint.run(), null))) {
                microphone = capture;
                while (!control.cancelled() && !control.expired() && !capture.drained()) {
                    Microphone.Frame frame = capture.poll();
                    if (frame != null) {
                        try {
                            utterance.accept(frame.samples, frame.count);
                        } finally {
                            Arrays.fill(frame.samples, (short) 0);
                        }
                    }
                }
                if (!capture.failure.isEmpty()) {
                    result = Recognition.Result.failure(Recognition.Status.MICROPHONE);
                    detail = capture.failure;
                } else if (control.cancelled() || control.expired()) {
                    result = Recognition.Result.failure(Recognition.Status.TIMEOUT);
                } else if (capture.voicedFrames < 4) {
                    result = Recognition.Result.failure(Recognition.Status.NO_SPEECH);
                } else {
                    result = utterance.finish();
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
        return new Trial(result, microphone, elapsed, memory, detail);
    }

    private <T> void deliver(Recognition.Control control, Consumer<T> callback, T result) {
        main.post(() -> {
            if (active == control && !control.cancelled()) callback.accept(result);
        });
    }

    private static long millisSince(long nanos) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - nanos);
    }

    static Recognition.Result transcript(byte[] utf8) {
        if (utf8 == null) return Recognition.Result.failure(Recognition.Status.ENGINE_ERROR);
        String text = new String(utf8, StandardCharsets.UTF_8).trim();
        if (text.isEmpty()) return Recognition.Result.failure(Recognition.Status.NO_SPEECH);
        Recognition.Status status = AnswerAssessment.isHebrewAnswer(AnswerAssessment.normalize(text))
                ? Recognition.Status.TRANSCRIPT : Recognition.Status.UNRELIABLE;
        return new Recognition.Result(status, text);
    }
}
