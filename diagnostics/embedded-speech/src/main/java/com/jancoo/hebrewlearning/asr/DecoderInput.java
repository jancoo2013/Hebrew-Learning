package com.jancoo.hebrewlearning.asr;

import java.io.IOException;

final class DecoderInput {
    private final Recognition.Utterance utterance;
    private final Recognition.Control control;
    private final boolean zipformer;
    private int delivered;
    private Recognition.Status decoderStatus;

    DecoderInput(Recognition.Utterance utterance, Recognition.Control control, boolean zipformer) {
        this.utterance = utterance;
        this.control = control;
        this.zipformer = zipformer;
    }

    void accept(short[] pcm, int count) throws IOException {
        if (control.cancelled() || control.expired()) return;
        utterance.accept(pcm, count);
        delivered += count;
    }

    Recognition.Result finish(PcmMetrics metrics) throws IOException {
        if (control.cancelled()) return Recognition.Result.failure(Recognition.Status.CANCELLED);
        if (control.expired()) return Recognition.Result.failure(Recognition.Status.TIMEOUT);
        Recognition.Status signal = metrics.signalStatus();
        if (!zipformer && signal != null) return Recognition.Result.failure(Recognition.Status.NO_SPEECH);
        Recognition.Result raw = utterance.finish();
        decoderStatus = raw.status;
        if (raw.status == Recognition.Status.ENGINE_ERROR || !zipformer) return raw;
        // Preserve raw output for diagnosis even if the signal cannot support assessment.
        if (signal != null) return new Recognition.Result(signal, raw.text);
        return raw;
    }

    String describe() {
        return "engine_samples=" + delivered + " | decoder_iterations=" + utterance.decoderIterations()
                + " | decoder_status=" + (decoderStatus == null ? "not_finalized" : decoderStatus);
    }
}
