package com.jancoo.hebrewlearning.asr;

import java.util.Arrays;

/** One attempt's PCM16. Discarding also blocks writes from a cancelled capture. */
final class Recording {
    static final int MAX_SAMPLES = (int) (Microphone.CAPTURE_MS * Recognition.SAMPLE_RATE / 1000);
    static final int CAPACITY_BYTES = MAX_SAMPLES * Short.BYTES;
    private short[] pcm;
    private int size;
    private boolean discarded;

    synchronized void append(short[] samples, int count) {
        if (discarded || count == 0) return;
        if (pcm == null) pcm = new short[MAX_SAMPLES];
        System.arraycopy(samples, 0, pcm, size, count);
        size += count;
    }

    synchronized int size() { return size; }

    synchronized SpeechAttempt.Playback start(SpeechAttempt.Player player, Runnable onEnd) {
        return player.play(pcm, size, onEnd);
    }

    synchronized void discard() {
        discarded = true;
        if (pcm != null) Arrays.fill(pcm, (short) 0);
        pcm = null;
        size = 0;
    }
}
