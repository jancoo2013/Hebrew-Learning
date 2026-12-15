package com.jancoo.hebrewlearning.asr;

import android.annotation.SuppressLint;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.SystemClock;
import java.util.Arrays;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

final class Microphone implements AutoCloseable {
    static final int FRAME_SAMPLES = 320;
    static final long CAPTURE_MS = 8000;
    static final long FINALIZE_MS = 10000;
    private static final int FRAME_LIMIT = (int) (CAPTURE_MS / 20);

    static final class Frame {
        final short[] samples;
        final int count;

        Frame(short[] samples, int count) {
            this.samples = samples;
            this.count = count;
        }
    }

    private final Recognition.Control control;
    private final ArrayBlockingQueue<Frame> frames = new ArrayBlockingQueue<>(FRAME_LIMIT + 1);
    private final Thread thread;
    private final Runnable onReady;
    private final Runnable onEndpoint;
    volatile boolean finished;
    volatile long endNanos;
    volatile boolean manualEnd;
    volatile int voicedFrames;
    volatile String failure = "";

    Microphone(Recognition.Control control, Runnable onReady, Runnable onEndpoint) {
        this.control = control;
        this.onReady = onReady;
        this.onEndpoint = onEndpoint;
        thread = new Thread(this::capture, "hebrew-microphone");
        thread.start();
    }

    Frame poll() throws InterruptedException {
        return frames.poll(25, TimeUnit.MILLISECONDS);
    }

    boolean drained() {
        return finished && frames.isEmpty();
    }

    @SuppressLint("MissingPermission") // Permission is requested by the caller before start.
    private void capture() {
        AudioRecord audio = null;
        try {
            int minBytes = AudioRecord.getMinBufferSize(Recognition.SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (minBytes <= 0) throw new IllegalStateException("PCM16 mono is unavailable");
            audio = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    Recognition.SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(minBytes * 2, FRAME_SAMPLES * 8));
            if (audio.getState() != AudioRecord.STATE_INITIALIZED
                    || audio.getSampleRate() != Recognition.SAMPLE_RATE) {
                throw new IllegalStateException("16 kHz microphone initialization failed");
            }
            if (control.cancelled()) return;
            audio.startRecording();
            if (audio.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                throw new IllegalStateException("Microphone did not start");
            }
            onReady.run();
            long until = SystemClock.elapsedRealtime() + CAPTURE_MS;
            int accepted = 0;
            int filled = 0;
            short[] pcm = new short[FRAME_SAMPLES];
            while (!control.cancelled() && !control.stopped() && accepted < FRAME_LIMIT
                    && SystemClock.elapsedRealtime() < until) {
                int count = audio.read(pcm, filled, pcm.length - filled, AudioRecord.READ_NON_BLOCKING);
                if (count < 0) throw new IllegalStateException("AudioRecord.read: " + count);
                if (count == 0) {
                    SystemClock.sleep(5);
                    continue;
                }
                filled += count;
                if (filled == pcm.length) {
                    emit(pcm, filled);
                    pcm = new short[FRAME_SAMPLES];
                    filled = 0;
                    accepted++;
                }
            }
            manualEnd = control.stopped();
            endNanos = System.nanoTime();
            control.deadline(endNanos + TimeUnit.MILLISECONDS.toNanos(FINALIZE_MS));
            onEndpoint.run();
            if (filled > 0 && !control.cancelled()) emit(pcm, filled);
        } catch (RuntimeException error) {
            failure = error.toString();
        } finally {
            if (audio != null) {
                try {
                    if (audio.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) audio.stop();
                } catch (IllegalStateException error) {
                    failure = error.toString();
                } finally {
                    audio.release();
                }
            }
            finished = true;
        }
    }

    private void emit(short[] samples, int count) {
        // A minimum RMS rejects digital silence. Energy alone cannot establish speech or speaker.
        long power = 0;
        for (int i = 0; i < count; i++) power += (long) samples[i] * samples[i];
        if (count == FRAME_SAMPLES && power >= 160L * 160 * count) voicedFrames++;
        if (!frames.offer(new Frame(samples, count))) throw new IllegalStateException("PCM queue full");
    }

    @Override public void close() {
        if (!finished) control.stop();
        try {
            thread.join(500);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        Frame frame;
        while ((frame = frames.poll()) != null) Arrays.fill(frame.samples, (short) 0);
    }
}
