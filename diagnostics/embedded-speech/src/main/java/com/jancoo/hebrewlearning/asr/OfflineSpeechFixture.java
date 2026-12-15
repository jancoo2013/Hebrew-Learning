package com.jancoo.hebrewlearning.asr;

import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;

final class OfflineSpeechFixture {
    static Recognition.Result decode(InputStream source, DecoderInput decoder,
                                     PcmMetrics metrics, Recognition.Control control) throws IOException {
        DataInputStream input = new DataInputStream(source);
        short[] pcm = new short[PcmMetrics.FRAME_SAMPLES];
        while (!control.cancelled() && !control.expired()) {
            int count = 0;
            while (count < pcm.length) {
                int low = input.read();
                if (low < 0) break;
                int high = input.read();
                if (high < 0) throw new EOFException("Incomplete PCM16 sample");
                pcm[count++] = (short) (low | high << 8);
            }
            if (count == 0) break;
            metrics.add(pcm, count);
            decoder.accept(pcm, count);
        }
        return decoder.finish(metrics);
    }

    private OfflineSpeechFixture() {}
}
