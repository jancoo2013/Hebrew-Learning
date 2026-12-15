package com.jancoo.hebrewlearning.asr;

/**
 * Conservative energy-based endpoint heuristic, not a speech classifier.
 * Only complete 20 ms PCM frames count. No automatic stop before activity,
 * and a new active frame resets the quiet timer. All PCM still reaches ASR.
 */
final class PauseEndpoint {
    static final int QUIET_FRAMES = 150; // 3 s at 16 kHz, 320 samples/frame.
    static final double ACTIVE_RMS = 100.0;
    private int startFrames;
    private int quietFrames;
    private boolean started;

    boolean accept(double rms) {
        if (rms >= ACTIVE_RMS) {
            quietFrames = 0;
            if (!started && ++startFrames >= 3) started = true;
        } else if (started) {
            quietFrames++;
        } else {
            startFrames = 0;
        }
        return started && quietFrames >= QUIET_FRAMES;
    }

    boolean started() { return started; }
    int quietMs() { return quietFrames * 20; }
}
