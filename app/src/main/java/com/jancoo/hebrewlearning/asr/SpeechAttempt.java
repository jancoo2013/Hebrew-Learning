package com.jancoo.hebrewlearning.asr;

import android.content.ComponentCallbacks2;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import java.io.IOException;
import java.util.Arrays;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Main-thread attempt state. The worker serializes model and utterance ownership. */
public final class SpeechAttempt {
    public enum Phase { IDLE, LOADING, RECORDING, RECOGNIZING, FINISHED }

    enum Mode { ASSESSMENT, ASSESSMENT_MANUAL, FREE_AUTO, FREE_MANUAL }

    public static final class State {
        public final Phase phase;
        public final Recognition.Result result;

        public final boolean hasRecording;
        public final boolean playing;
        public final boolean playbackFailed;
        public final String measurements;

        private State(Phase phase, Recognition.Result result, boolean hasRecording,
                      boolean playing, boolean playbackFailed, String measurements) {
            this.phase = phase;
            this.result = result;
            this.hasRecording = hasRecording;
            this.playing = playing;
            this.playbackFailed = playbackFailed;
            this.measurements = measurements;
        }
    }

    interface Capture {
        Recognition.Result record(Trial trial, DecoderInput input,
                                  Runnable ready, Runnable endpoint) throws IOException, InterruptedException;
    }

    interface Player {
        Playback play(short[] pcm, int count, Runnable onEnd);
    }

    interface Playback { void release(); }

    static final class Trial {
        final Recognition.Control control = new Recognition.Control();
        final Recording recording = new Recording();
        final Mode mode;
        String measurements = "";

        Trial(Mode mode) { this.mode = mode; }

        void accept(DecoderInput decoder, short[] pcm, int count) throws IOException {
            recording.append(pcm, count);
            if (decoder != null) decoder.accept(pcm, count);
        }

        Recognition.Result finish(DecoderInput decoder, Recognition.Status signal) throws IOException {
            return (mode == Mode.ASSESSMENT || mode == Mode.ASSESSMENT_MANUAL) ? decoder.finishProduction(signal) : decoder.finishFree();
        }
    }

    private static final Executor WORKER = Executors.newSingleThreadExecutor(
            runnable -> new Thread(runnable, "hebrew-recognition"));

    private static ZipformerModel processModel;

    private final Executor worker;
    private final Executor main;
    private final ZipformerModel model;
    private final Capture capture;
    private final Consumer<String> lifecycleDiagnostics;
    private boolean foreground;
    private State state = new State(Phase.IDLE, null, false, false, false, "");
    private final Player player;
    private Trial active;
    private Trial latest;
    private Playback playback;
    private long playbackGeneration;
    private Consumer<State> listener;

    public SpeechAttempt(Context context) {
        this(context.getApplicationContext(), new SpeechDiagnostics(context.getApplicationContext()));
    }

    private SpeechAttempt(Context application, SpeechDiagnostics diagnostics) {
        this(WORKER, new Handler(Looper.getMainLooper())::post, processModel(application, diagnostics),
                (trial, input, ready, endpoint) -> recordMicrophone(
                        trial, input, ready, endpoint, diagnostics),
                diagnostics::event, new RecordingPlayer());
    }

    private static synchronized ZipformerModel processModel(Context application, SpeechDiagnostics diagnostics) {
        if (processModel == null) {
            ZipformerModel owner = new ZipformerModel(() -> {
                EmbeddedModels assets = new EmbeddedModels(application, application.getNoBackupFilesDir());
                return new ZipformerBackend(assets.zipformerDirectory(new Recognition.Control()));
            }, diagnostics::withMemory);
            application.registerComponentCallbacks(new ComponentCallbacks2() {
                @Override public void onTrimMemory(int level) {
                    if (level >= TRIM_MEMORY_BACKGROUND) evict("background_memory_pressure");
                }

                @Override public void onLowMemory() { evict("low_memory"); }
                @Override public void onConfigurationChanged(Configuration configuration) {}

                private void evict(String reason) {
                    // Queue eviction behind any active utterance. UI_HIDDEN alone keeps it warm.
                    WORKER.execute(() -> owner.release(reason));
                }
            });
            processModel = owner;
        }
        return processModel;
    }

    SpeechAttempt(Executor worker, Executor main, ZipformerModel model, Capture capture,
                  Consumer<String> lifecycleDiagnostics, Player player) {
        this.worker = worker;
        this.main = main;
        this.model = model;
        this.capture = capture;
        this.lifecycleDiagnostics = lifecycleDiagnostics;
        this.player = player;
    }

    public void setForeground(boolean foreground) {
        if (this.foreground == foreground) return;
        this.foreground = foreground;
        lifecycleDiagnostics.accept(foreground ? "activity=foreground" : "activity=background");
        if (!foreground) {
            if (active != null) cancel();
            else {
                clearRecording();
                update(state.phase, state.result);
            }
        }
    }

    public void observe(Consumer<State> listener) {
        this.listener = listener;
        listener.accept(state);
    }

    public void detach() {
        listener = null;
        cancel();
    }

    public void start() { start(Mode.ASSESSMENT); }

    public void startAssessment(boolean autoEnd) { start(autoEnd ? Mode.ASSESSMENT : Mode.ASSESSMENT_MANUAL); }

    public void startFree(boolean autoEnd) { start(autoEnd ? Mode.FREE_AUTO : Mode.FREE_MANUAL); }

    private void start(Mode mode) {
        if (!foreground || active != null) return;
        clearRecording(); // Release playback before queuing a microphone start.
        Trial trial = new Trial(mode);
        active = trial;
        update(Phase.LOADING, null);
        worker.execute(() -> {
            if (trial.control.cancelled()) return;
            Recognition.Result result = recognize(trial);
            if (!trial.measurements.isEmpty()) {
                trial.measurements = "model_init_count=" + model.initializations() + " | " + trial.measurements;
            }
            publish(trial, Phase.FINISHED, result);
        });
    }

    public void stop() {
        if (active == null || state.phase != Phase.RECORDING) return;
        active.control.stop();
        update(Phase.RECOGNIZING, null);
    }

    public void cancel() {
        if (active != null) {
            active.control.cancel();
            active.recording.discard();
            active = null;
        }
        clearRecording();
        update(Phase.IDLE, null);
    }

    public void play() {
        if (!foreground || active != null || !state.hasRecording || playback != null) return;
        long generation = ++playbackGeneration;
        try {
            playback = latest.recording.start(player, () -> main.execute(() -> {
                if (playbackGeneration == generation) stopPlayback();
            }));
            update(state.phase, state.result);
        } catch (RuntimeException error) {
            lifecycleDiagnostics.accept("playback_error=" + error.getClass().getSimpleName());
            update(state.phase, state.result, true);
        }
    }

    public void stopPlayback() {
        if (playback == null) return;
        releasePlayback();
        update(state.phase, state.result);
    }

    private void releasePlayback() {
        playbackGeneration++;
        Playback old = playback;
        playback = null;
        if (old != null) old.release();
    }

    private void clearRecording() {
        releasePlayback();
        if (latest != null) {
            latest.recording.discard();
            latest = null;
        }
    }

    private Recognition.Result recognize(Trial trial) {
        Recognition.Control control = trial.control;
        try {
            Recognition.Backend backend = model.acquire(control);
            if (backend == null || control.cancelled()) {
                return Recognition.Result.failure(Recognition.Status.CANCELLED);
            }
            try (Recognition.Utterance utterance = backend.begin(control)) {
                Recognition.Result result = capture.record(trial, new DecoderInput(utterance, control, true),
                        () -> publish(trial, Phase.RECORDING, null),
                        () -> publish(trial, Phase.RECOGNIZING, null));
                if (result.status != Recognition.Status.ENGINE_ERROR) return result;
            }
            model.release("engine_error");
            return Recognition.Result.failure(Recognition.Status.ENGINE_ERROR);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return Recognition.Result.failure(Recognition.Status.CANCELLED);
        } catch (EmbeddedModels.Unavailable unavailable) {
            return Recognition.Result.failure(unavailable.status);
        } catch (IOException | RuntimeException | LinkageError error) {
            model.release("engine_error");
            return Recognition.Result.failure(Recognition.Status.ENGINE_ERROR);
        }
    }

    private static Recognition.Result recordMicrophone(Trial trial, DecoderInput input,
                                                       Runnable ready, Runnable endpoint,
                                                       SpeechDiagnostics diagnostics)
            throws IOException, InterruptedException {
        Recognition.Control control = trial.control;
        Microphone microphone = new Microphone(control, trial.mode != Mode.FREE_MANUAL && trial.mode != Mode.ASSESSMENT_MANUAL, ready, endpoint);
        Recognition.Status status = Recognition.Status.ENGINE_ERROR;
        long finalNanos = 0;
        try (microphone) {
            boolean decoderFailed = false;
            while (!control.cancelled() && !microphone.drained()) {
                Microphone.Frame frame = microphone.poll();
                if (frame == null) continue;
                try {
                    trial.accept(decoderFailed ? null : input, frame.samples, frame.count);
                } catch (IOException | RuntimeException | LinkageError error) {
                    decoderFailed = true;
                    control.stop();
                } finally {
                    Arrays.fill(frame.samples, (short) 0);
                }
            }
            Recognition.Result result;
            if (control.cancelled()) {
                result = Recognition.Result.failure(Recognition.Status.CANCELLED);
            } else if (decoderFailed) {
                result = Recognition.Result.failure(Recognition.Status.ENGINE_ERROR);
            } else if (!microphone.failure.isEmpty() || microphone.clientSilenced) {
                result = Recognition.Result.failure(Recognition.Status.MICROPHONE);
            } else {
                result = trial.finish(input, microphone.signalStatus());
                if (control.expired()) result = Recognition.Result.failure(Recognition.Status.TIMEOUT);
            }
            status = result.status;
            finalNanos = System.nanoTime();
            return result;
        } finally {
            if (!control.cancelled()) {
                long end = microphone.endNanos;
                long latency = finalNanos != 0 && end != 0
                        ? TimeUnit.NANOSECONDS.toMillis(finalNanos - end) : -1;
                int samples = trial.recording.size();
                trial.measurements = "attempt=" + status + " | stop_to_final_ms=" + latency
                        + " | retained_samples=" + samples
                        + " | retained_pcm_capacity_bytes=" + (samples == 0 ? 0 : Recording.CAPACITY_BYTES)
                        + " | playback_pcm_bytes_est=" + samples * Short.BYTES
                        + " | " + input.describe() + " | " + microphone.describe();
                diagnostics.withMemory(trial.measurements);
            }
        }
    }

    private void publish(Trial trial, Phase phase, Recognition.Result result) {
        main.execute(() -> {
            if (active != trial || trial.control.cancelled()) return;
            if (phase == Phase.FINISHED) {
                active = null;
                latest = trial;
            }
            update(phase, result);
        });
    }

    private void update(Phase phase, Recognition.Result result) {
        update(phase, result, false);
    }

    private void update(Phase phase, Recognition.Result result, boolean playbackFailed) {
        boolean hasRecording = latest != null && latest.recording.size() > 0;
        String measurements = latest != null ? latest.measurements : "";
        state = new State(phase, result, hasRecording, playback != null, playbackFailed, measurements);
        if (listener != null) listener.accept(state);
    }
}
