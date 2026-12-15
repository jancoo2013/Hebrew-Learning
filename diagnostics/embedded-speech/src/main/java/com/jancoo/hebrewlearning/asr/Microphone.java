package com.jancoo.hebrewlearning.asr;

import android.annotation.SuppressLint;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioRecordingConfiguration;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.SystemClock;
import java.util.Arrays;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;

final class Microphone implements AutoCloseable {
    static final int FRAME_SAMPLES = PcmMetrics.FRAME_SAMPLES;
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

    private final int source;
    private final Recognition.Control control;
    private final ArrayBlockingQueue<Frame> frames = new ArrayBlockingQueue<>(FRAME_LIMIT + 1);
    private final Thread thread;
    private final Runnable onReady;
    private final Runnable onEndpoint;
    volatile boolean finished;
    volatile long endNanos;
    volatile boolean manualEnd;
    final PcmMetrics metrics = new PcmMetrics();
    private final IntConsumer onLevel;
    private long nextLevelMs;
    volatile int sampleRate;
    volatile long startedNanos;
    volatile String route = "unavailable";
    volatile boolean clientSilenced;
    private boolean recordingConfigObserved;
    volatile String failure = "";

    Microphone(Recognition.Control control, int source, Runnable onReady, Runnable onEndpoint, IntConsumer onLevel) {
        this.source = source;
        this.control = control;
        this.onReady = onReady;
        this.onEndpoint = onEndpoint;
        this.onLevel = onLevel;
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
            audio = new AudioRecord(source,
                    Recognition.SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(minBytes * 2, FRAME_SAMPLES * 8));
            if (audio.getState() != AudioRecord.STATE_INITIALIZED
                    || audio.getSampleRate() != Recognition.SAMPLE_RATE) {
                throw new IllegalStateException("16 kHz microphone initialization failed");
            }
            sampleRate = audio.getSampleRate();
            if (audio.getChannelCount() != 1 || audio.getAudioFormat() != AudioFormat.ENCODING_PCM_16BIT) {
                throw new IllegalStateException("Unexpected microphone PCM format");
            }
            if (control.cancelled()) return;
            audio.startRecording();
            if (audio.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                throw new IllegalStateException("Microphone did not start");
            }
            startedNanos = System.nanoTime();
            inspectRoute(audio);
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
                    emit(audio, pcm, filled);
                    pcm = new short[FRAME_SAMPLES];
                    filled = 0;
                    accepted++;
                }
            }
            manualEnd = control.stopped();
            endNanos = System.nanoTime();
            control.deadline(endNanos + TimeUnit.MILLISECONDS.toNanos(FINALIZE_MS));
            onEndpoint.run();
            if (filled > 0 && !control.cancelled()) emit(audio, pcm, filled);
        } catch (RuntimeException error) {
            failure = error.toString();
        } finally {
            if (startedNanos != 0 && endNanos == 0) endNanos = System.nanoTime();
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

    private void emit(AudioRecord audio, short[] samples, int count) {
        double rms = metrics.add(samples, count);
        if (!frames.offer(new Frame(samples, count))) throw new IllegalStateException("PCM queue full");
        long now = SystemClock.elapsedRealtime();
        if (now >= nextLevelMs) {
            nextLevelMs = now + 80;
            inspectRoute(audio);
            onLevel.accept(PcmMetrics.meter(rms));
        }
    }

    private void inspectRoute(AudioRecord audio) {
        AudioDeviceInfo device = audio.getRoutedDevice();
        if (device != null) {
            String current = device.getType() + ":" + device.getId();
            String latest = route.substring(route.lastIndexOf('>') + 1);
            if (!current.equals(latest)) route = route.equals("unavailable") ? current : route + ">" + current;
        }
        if (Build.VERSION.SDK_INT >= 29) {
            AudioRecordingConfiguration config = audio.getActiveRecordingConfiguration();
            if (config != null) {
                recordingConfigObserved = true;
                clientSilenced |= config.isClientSilenced();
            }
        }
    }

    String describe() {
        long wallMs = startedNanos == 0 || endNanos == 0
                ? -1 : TimeUnit.NANOSECONDS.toMillis(endNanos - startedNanos);
        return "source=" + sourceName(source) + " | route_type:id=" + route
                + " | android_client_silenced=" + (recordingConfigObserved ? clientSilenced : "unknown")
                + " | capture_wall_ms=" + wallMs + " | " + metrics.describe(sampleRate);
    }

    private static String sourceName(int source) {
        switch (source) {
            case MediaRecorder.AudioSource.MIC: return "MIC";
            case MediaRecorder.AudioSource.UNPROCESSED: return "UNPROCESSED";
            case MediaRecorder.AudioSource.VOICE_RECOGNITION: return "VOICE_RECOGNITION";
            default: return Integer.toString(source);
        }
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
