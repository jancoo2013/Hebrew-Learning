package com.jancoo.hebrewlearning.asr;

import android.content.res.AssetManager;
import java.io.IOException;
import java.util.Arrays;

final class WhisperBackend implements Recognition.Backend {
    static final int MAX_SAMPLES = Recognition.SAMPLE_RATE * 8;
    private long model;

    WhisperBackend(AssetManager assets) throws IOException {
        System.loadLibrary("heb_whisper");
        model = open(assets);
        if (model == 0) throw new IOException("whisper.cpp model initialization failed");
    }

    @Override public Recognition.Utterance begin(Recognition.Control control) {
        return new Recognition.Utterance() {
            private final short[] buffer = new short[MAX_SAMPLES];
            private int length;

            @Override public void accept(short[] pcm, int count) throws IOException {
                if (count > buffer.length - length) throw new IOException("PCM limit");
                System.arraycopy(pcm, 0, buffer, length, count);
                length += count;
            }

            @Override public Recognition.Result finish() {
                return Recognition.transcript(decode(model, buffer, length, control), Recognition.Status.NO_SPEECH);
            }

            @Override public void close() {
                Arrays.fill(buffer, (short) 0);
            }
        };
    }

    @Override public void close() {
        if (model != 0) {
            free(model);
            model = 0;
        }
    }

    private static native long open(AssetManager assets);
    private static native byte[] decode(long handle, short[] samples, int count,
                                        Recognition.Control control);
    private static native void free(long handle);
}
