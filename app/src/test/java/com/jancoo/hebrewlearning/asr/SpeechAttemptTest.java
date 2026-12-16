package com.jancoo.hebrewlearning.asr;

import static com.jancoo.hebrewlearning.asr.SpeechAttempt.Phase.*;
import static org.junit.Assert.*;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import org.junit.Test;

public class SpeechAttemptTest {
    private final Queue<Runnable> worker = new ArrayDeque<>();
    private final Queue<Runnable> main = new ArrayDeque<>();
    private final List<SpeechAttempt.State> states = new ArrayList<>();
    private final List<String> diagnostics = new ArrayList<>();
    private int loads;
    private int releases;
    private int closes;
    private boolean failLoad;
    private Recognition.Control control;
    private final ZipformerModel model = new ZipformerModel(() -> {
        loads++;
        if (failLoad) throw new IOException("Initialization failed");
        return new Recognition.Backend() {
            @Override public Recognition.Utterance begin(Recognition.Control ignored) {
                return new Recognition.Utterance() {
                    @Override public void accept(short[] pcm, int count) {}
                    @Override public Recognition.Result finish() {
                        return new Recognition.Result(Recognition.Status.TRANSCRIPT, "בית");
                    }
                    @Override public void close() { closes++; }
                };
            }
            @Override public void close() { releases++; }
        };
    }, diagnostics::add);

    @Test public void manualStopCompletesAndTheNextAttemptReusesTheModel() {
        SpeechAttempt session = session((trial, decoder, ready, endpoint) -> {
            ready.run();
            main.remove().run();
            currentPhase(RECORDING);
            sessionFromCallback.stop();
            assertTrue(trial.control.stopped());
            endpoint.run();
            return new Recognition.Result(Recognition.Status.TRANSCRIPT, "בית");
        });
        session.start();
        session.start();
        assertEquals(1, worker.size());
        currentPhase(LOADING);
        worker.remove().run();
        currentPhase(RECOGNIZING);
        dispatchMain();
        currentPhase(FINISHED);
        assertEquals("בית", states.get(states.size() - 1).result.text);
        session.start();
        worker.remove().run();
        dispatchMain();
        assertEquals(1, loads);
        assertEquals(2, closes);
        session.setForeground(false);
        currentPhase(FINISHED);
        assertTrue(worker.isEmpty());
        assertEquals(0, releases);
    }

    @Test public void cancelledAttemptCannotPublishQueuedResultsToNewAttempt() {
        SpeechAttempt session = session((trial, decoder, ready, endpoint) -> {
            control = trial.control;
            ready.run();
            endpoint.run();
            return new Recognition.Result(Recognition.Status.TRANSCRIPT, "בית");
        });
        session.start();
        worker.remove().run();
        main.remove().run();
        currentPhase(RECORDING);
        session.cancel();
        currentPhase(IDLE);
        assertTrue(control.cancelled());
        session.start();
        dispatchMain();
        currentPhase(LOADING);
        assertEquals(1, closes);
        session.detach();
        worker.remove().run();
        assertTrue(main.isEmpty());
    }

    @Test public void failedInitializationCanBeRetriedAndUnloadClearsTheModel() {
        SpeechAttempt session = session((trial, decoder, ready, endpoint) -> {
            ready.run();
            endpoint.run();
            return Recognition.Result.failure(Recognition.Status.EMPTY_DECODER_OUTPUT);
        });
        failLoad = true;
        session.start();
        worker.remove().run();
        dispatchMain();
        assertEquals(Recognition.Status.ENGINE_ERROR, states.get(states.size() - 1).result.status);
        assertEquals(0, closes);
        failLoad = false;
        session.start();
        worker.remove().run();
        dispatchMain();
        currentPhase(FINISHED);
        assertEquals(2, loads);
        model.release("test_memory_pressure");
        assertEquals(1, releases);
        session.start();
        worker.remove().run();
        dispatchMain();
        assertEquals(3, loads);
    }

    @Test public void modelOpenedDuringCancellationStaysWarmForNextAttempt() throws Exception {
        Recognition.Control attempt = new Recognition.Control();
        ZipformerModel shared = new ZipformerModel(() -> {
            Recognition.Backend backend = model.acquire(new Recognition.Control());
            attempt.cancel();
            return backend;
        }, diagnostics::add);
        assertNull(shared.acquire(attempt));
        assertEquals(0, releases);
        assertNotNull(shared.acquire(new Recognition.Control()));
        assertEquals(1, loads);
        assertTrue(diagnostics.stream().anyMatch(value -> value.equals("model=warm_reuse init_count=1")));
        shared.release("test_eviction");
        assertEquals(1, releases);
    }

    @Test public void backgroundCancelsActiveCaptureAndBlocksNewCaptureUntilForeground() {
        SpeechAttempt session = session((trial, decoder, ready, endpoint) -> {
            ready.run();
            main.remove().run();
            sessionFromCallback.setForeground(false);
            assertTrue(trial.control.cancelled());
            sessionFromCallback.start();
            assertTrue(worker.isEmpty());
            return Recognition.Result.failure(Recognition.Status.CANCELLED);
        });
        session.start();
        worker.remove().run();
        dispatchMain();
        currentPhase(IDLE);
        assertEquals(1, closes);
        assertEquals(0, releases);
        assertTrue(diagnostics.contains("activity=background"));

        SpeechAttempt recreated = session((attempt, decoder, ready, endpoint) ->
                new Recognition.Result(Recognition.Status.TRANSCRIPT, "בית"));
        recreated.start();
        worker.remove().run();
        dispatchMain();
        currentPhase(FINISHED);
        assertEquals(1, loads);
    }

    @Test public void overlappingControllersOnTheProcessWorkerInitializeOnlyOnce() {
        SpeechAttempt.Capture capture = (attempt, decoder, ready, endpoint) ->
                Recognition.Result.failure(Recognition.Status.NO_SPEECH);
        SpeechAttempt first = session(capture);
        SpeechAttempt second = session(capture);
        first.start();
        second.start();
        assertEquals(2, worker.size());
        worker.remove().run();
        worker.remove().run();
        dispatchMain();
        assertEquals(1, loads);
        assertEquals(2, closes);
    }

    @Test public void decoderFailureReleasesModelAndNextAttemptReinitializes() {
        SpeechAttempt session = session((attempt, decoder, ready, endpoint) ->
                Recognition.Result.failure(Recognition.Status.ENGINE_ERROR));
        session.start();
        worker.remove().run();
        dispatchMain();
        currentPhase(FINISHED);
        assertEquals(1, releases);
        assertEquals(1, closes);

        session.start();
        worker.remove().run();
        dispatchMain();
        assertEquals(2, loads);
        assertTrue(diagnostics.stream().anyMatch(value -> value.contains("reason=engine_error init_count=2")));
    }

    private short[] played;
    private Runnable playbackEnd;
    private int playbackStarts;
    private int playbackReleases;

    @Test public void recordingCanBeReplayedAfterEmptyRecognitionAndIsReplacedAtStart() {
        short[] captured = {Short.MIN_VALUE, 0, 173, Short.MAX_VALUE};
        SpeechAttempt session = session((trial, decoder, ready, endpoint) -> {
            trial.accept(decoder, captured, captured.length - 1);
            return Recognition.Result.failure(Recognition.Status.EMPTY_DECODER_OUTPUT);
        });
        session.start();
        dispatchAttempt();
        assertTrue(lastState().hasRecording);
        session.play();
        assertTrue(lastState().playing);
        assertArrayEquals(new short[]{Short.MIN_VALUE, 0, 173}, played);
        Runnable firstEnd = playbackEnd;
        firstEnd.run();
        dispatchMain();
        assertFalse(lastState().playing);
        session.play();
        assertEquals(2, playbackStarts);

        firstEnd.run();
        dispatchMain();
        assertTrue(lastState().playing);
        session.start();
        assertFalse(lastState().hasRecording);
        assertFalse(lastState().playing);
        assertEquals(2, playbackReleases);
        session.play();
        assertEquals(2, playbackStarts);
        dispatchAttempt();
        assertTrue(lastState().hasRecording);
        assertEquals(1, loads);
    }

    @Test public void backgroundingAndDetachingClearAudioAndReleasePlayback() {
        SpeechAttempt session = session((trial, decoder, ready, endpoint) -> {
            trial.accept(decoder, new short[]{42}, 1);
            return Recognition.Result.failure(Recognition.Status.ENGINE_ERROR);
        });
        session.start();
        dispatchAttempt();
        session.play();
        session.setForeground(false);
        assertFalse(lastState().hasRecording);
        assertFalse(lastState().playing);
        assertEquals(1, playbackReleases);
        session.setForeground(true);
        session.play();
        assertEquals(1, playbackStarts);
        session.start();
        dispatchAttempt();
        session.play();
        session.detach();
        assertEquals(2, playbackReleases);
        session.observe(states::add);
        assertFalse(lastState().hasRecording);
        currentPhase(IDLE);
    }

    @Test public void freeModesKeepRawTranscriptAndShareTheAssessmentModel() {
        List<SpeechAttempt.Mode> modes = new ArrayList<>();
        SpeechAttempt session = session((trial, decoder, ready, endpoint) -> {
            modes.add(trial.mode);
            trial.measurements = "captured=0";
            return trial.finish(decoder, Recognition.Status.NO_SPEECH);
        });
        session.startFree(false);
        dispatchAttempt();
        assertEquals("בית", lastState().result.text);
        assertTrue(lastState().measurements.contains("model_init_count=1"));
        session.startFree(true);
        dispatchAttempt();
        session.start();
        dispatchAttempt();
        assertEquals(List.of(SpeechAttempt.Mode.FREE_MANUAL, SpeechAttempt.Mode.FREE_AUTO,
                SpeechAttempt.Mode.ASSESSMENT), modes);
        assertTrue(lastState().measurements.contains("captured=0"));
        assertEquals(Recognition.Status.NO_SPEECH, lastState().result.status);
        assertEquals(1, loads);
    }

    @Test public void manualAssessmentUsesProductionGateAndKeepsFailedRecording() {
        List<SpeechAttempt.Mode> modes = new ArrayList<>();
        SpeechAttempt session = session((trial, decoder, ready, endpoint) -> {
            modes.add(trial.mode);
            trial.accept(decoder, new short[]{10, 20, -10}, 3);
            trial.measurements = "captured=3";
            return trial.finish(decoder, Recognition.Status.NO_SPEECH);
        });
        session.startAssessment(false);
        dispatchAttempt();
        assertEquals(Recognition.Status.NO_SPEECH, lastState().result.status);
        assertTrue(lastState().hasRecording);
        assertTrue(lastState().measurements.contains("captured=3"));
        session.play();
        assertArrayEquals(new short[]{10, 20, -10}, played);
        session.cancel();
        assertFalse(lastState().hasRecording);
        session.startAssessment(true);
        dispatchAttempt();
        assertEquals(List.of(SpeechAttempt.Mode.ASSESSMENT_MANUAL, SpeechAttempt.Mode.ASSESSMENT), modes);
        assertEquals(1, loads);
    }

    private SpeechAttempt.State lastState() { return states.get(states.size() - 1); }

    private void dispatchAttempt() {
        worker.remove().run();
        dispatchMain();
    }

    private SpeechAttempt sessionFromCallback;

    private SpeechAttempt session(SpeechAttempt.Capture capture) {
        SpeechAttempt session = new SpeechAttempt(worker::add, main::add, model, capture, diagnostics::add, (pcm, count, onEnd) -> {
            played = java.util.Arrays.copyOf(pcm, count);
            playbackEnd = onEnd;
            playbackStarts++;
            return () -> playbackReleases++;
        });
        session.setForeground(true);
        session.observe(states::add);
        sessionFromCallback = session;
        return session;
    }

    private void dispatchMain() {
        while (!main.isEmpty()) main.remove().run();
    }

    private void currentPhase(SpeechAttempt.Phase expected) {
        assertEquals(expected, states.get(states.size() - 1).phase);
    }
}
