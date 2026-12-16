package com.jancoo.hebrewlearning.asr;

import java.util.Locale;

final class PcmMetrics {
    static final int FRAME_SAMPLES = 320;
    private int samples;
    private int zeros;
    private int peak;
    private int clipped;
    private long sum;
    private int voicedFrames;
    private long power;

    // RMS 160 PCM units over a full 20 ms frame is an assessment heuristic.
    synchronized double add(short[] pcm, int count) {
        return add(pcm, count, false);
    }

    synchronized double add(short[] pcm, int count, boolean centered) {
        long framePower = 0;
        long frameSum = 0;
        for (int i = 0; i < count; i++) {
            int value = pcm[i];
            if (value == 0) zeros++;
            if (value == Short.MIN_VALUE || value == Short.MAX_VALUE) clipped++;
            frameSum += value;
            peak = Math.max(peak, Math.abs(value));
            framePower += (long) value * value;
        }
        samples += count;
        sum += frameSum;
        power += framePower;
        if (count == FRAME_SAMPLES && framePower >= 160L * 160 * count) voicedFrames++;
        return centered ? SpeechActivity.centeredRms(frameSum, framePower, count)
                : Math.sqrt((double) framePower / count);
    }

    synchronized Recognition.Status signalStatus() {
        if (samples == 0 || zeros == samples) return Recognition.Status.MICROPHONE_SILENCE;
        return voicedFrames < 4 ? Recognition.Status.INSUFFICIENT_SIGNAL : null;
    }

    synchronized String describe(int rate) {
        return String.format(Locale.ROOT,
                "sample_rate_Hz=%d | pcm_ms=%.1f | samples=%d | rms_pcm16=%.2f"
                + " | peak_pcm16=%d | zero_pct=%.2f | voiced_frames=%d | clipped_pct=%.4f | dc_mean=%.2f",
                rate, rate == 0 ? 0 : samples * 1000.0 / rate, samples,
                samples == 0 ? 0 : Math.sqrt((double) power / samples),
                peak, samples == 0 ? Double.NaN : zeros * 100.0 / samples, voicedFrames,
                samples == 0 ? 0 : clipped * 100.0 / samples, samples == 0 ? 0 : (double) sum / samples);
    }

    static int meter(double rms) {
        // Display -60 to 0 dBFS on a 0..100 scale; no gain is applied to PCM.
        if (rms <= 0) return 0;
        return (int) Math.max(0, Math.min(100, (20 * Math.log10(rms / 32768.0) + 60) * 100 / 60));
    }
}
