package com.jancoo.hebrewlearning.asr;

import java.util.Arrays;
import java.util.Locale;

/** Energy-based activity detection on complete 20 ms frames. Audio is never gated. */
final class SpeechActivity {
    // 100 ms estimates the initial floor while the original samples continue to ASR.
    private final double[] startup = new double[5];
    private int frameCount;
    private double noiseFloor;
    private double initialFloor;
    private int recentActivity;
    private int quietFrames;
    private int onsetFrame = -1;
    private int lastActiveFrame = -1;
    private int firstActiveFrame = -1;

    boolean accept(double rms) {
        if (frameCount < startup.length) {
            startup[frameCount++] = rms;
            if (frameCount == startup.length) {
                double[] ordered = startup.clone();
                Arrays.sort(ordered);
                initialFloor = noiseFloor = ordered[1]; // Ignore one unusually low frame.
                for (int i = 0; i < startup.length; i++) evaluate(startup[i], i + 1);
            }
            return false;
        }
        evaluate(rms, ++frameCount);
        return quietFrames >= PauseEndpoint.QUIET_FRAMES;
    }

    private void evaluate(double rms, int frame) {
        // Onset needs four of six frames above ~8 dB SNR and -58 dBFS. The
        // lower sustain threshold (~4.6 dB SNR) gives quiet phonemes room.
        double threshold = started() ? Math.max(30, noiseFloor * 1.7) : Math.max(40, noiseFloor * 2.5);
        boolean active = rms >= threshold;
        if (active) lastActiveFrame = frame;
        if (started()) {
            quietFrames = active ? 0 : quietFrames + 1;
        } else {
            recentActivity = ((recentActivity << 1) | (active ? 1 : 0)) & 0b111111;
            if (Integer.bitCount(recentActivity) >= 4) {
                onsetFrame = frame;
                firstActiveFrame = frame - (31 - Integer.numberOfLeadingZeros(recentActivity));
            }
        }

        // Learn from quieter frames only. A 200 ms fall time follows a drop in
        // ambient level while the 2 s rise keeps speech from raising its own gate.
        if (!active) noiseFloor += (rms - noiseFloor) * (rms < noiseFloor ? 0.1 : 0.01);
    }

    boolean started() { return onsetFrame >= 0; }

    String describe() {
        return String.format(Locale.ROOT,
                "speech_activity=%s | onset_confirmed_ms_est=%d | leading_quiet_ms_est=%d"
                + " | last_active_ms_est=%d | trailing_quiet_full_frames_ms_est=%d"
                + " | initial_noise_rms_est=%.1f | noise_rms_est=%.1f | next_onset_rms=%.1f",
                started(), started() ? onsetFrame * 20 : -1, started() ? (firstActiveFrame - 1) * 20 : -1,
                started() ? lastActiveFrame * 20 : -1, started() ? quietFrames * 20 : -1,
                frameCount >= startup.length ? initialFloor : Double.NaN,
                frameCount >= startup.length ? noiseFloor : Double.NaN,
                Math.max(40, noiseFloor * 2.5));
    }

    static double centeredRms(long sum, long power, int count) {
        double mean = (double) sum / count;
        return Math.sqrt(Math.max(0, (double) power / count - mean * mean));
    }
}
