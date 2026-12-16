package com.jancoo.hebrewlearning.asr;

import java.io.IOException;

final class ZipformerBackend implements Recognition.Backend {
    private long model;

    ZipformerBackend(String directory) throws IOException {
        System.loadLibrary("heb_zipformer");
        model = open(directory);
        if (model == 0) throw new IOException("sherpa-onnx model initialization failed");
    }

    @Override public Recognition.Utterance begin(Recognition.Control control) throws IOException {
        long stream = newStream(model);
        if (stream == 0) throw new IOException("sherpa-onnx stream initialization failed");
        return new Recognition.Utterance() {
            private int iterations;

            @Override public void accept(short[] pcm, int count) throws IOException {
                int decoded = feed(model, stream, pcm, count);
                if (decoded < 0) throw new IOException("sherpa-onnx streaming decode failed");
                iterations += decoded;
            }

            @Override public Recognition.Result finish() {
                int[] decoded = new int[1];
                byte[] text = finishStream(model, stream, decoded);
                iterations += decoded[0];
                return Recognition.transcript(text, Recognition.Status.EMPTY_DECODER_OUTPUT);
            }

            @Override public int decoderIterations() { return iterations; }

            @Override public void close() {
                freeStream(stream);
            }
        };
    }

    @Override public void close() {
        if (model != 0) {
            free(model);
            model = 0;
        }
    }

    private static native long open(String directory);
    private static native long newStream(long model);
    private static native int feed(long model, long stream, short[] pcm, int count);
    private static native byte[] finishStream(long model, long stream, int[] iterations);
    private static native void freeStream(long stream);
    private static native void free(long model);
}
