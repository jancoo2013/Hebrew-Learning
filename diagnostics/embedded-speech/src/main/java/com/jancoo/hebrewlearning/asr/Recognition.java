package com.jancoo.hebrewlearning.asr;

import java.io.Closeable;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

public final class Recognition {
    public static final int SAMPLE_RATE = 16000;

    public enum Kind { WHISPER, ZIPFORMER }

    public enum Status {
        TRANSCRIPT, NO_SPEECH, UNRELIABLE, MODEL_MISSING, MODEL_CORRUPT,
        TIMEOUT, CANCELLED, MICROPHONE, ENGINE_ERROR
    }

    public static final class Result {
        public final Status status;
        public final String text;

        public Result(Status status, String text) {
            this.status = status;
            this.text = text;
        }

        public static Result failure(Status status) {
            return new Result(status, "");
        }
    }

    public static final class Control {
        private final AtomicBoolean cancelled = new AtomicBoolean();
        private final AtomicBoolean stopped = new AtomicBoolean();
        private volatile long deadlineNanos;

        public void cancel() { cancelled.set(true); }
        public boolean cancelled() { return cancelled.get(); }
        public void stop() { stopped.set(true); }
        public boolean stopped() { return stopped.get(); }
        public void deadline(long value) { deadlineNanos = value; }
        public long deadlineNanos() { return deadlineNanos; }
        public boolean expired() {
            return deadlineNanos != 0 && System.nanoTime() - deadlineNanos >= 0;
        }
    }

    /** Model and utterance operations are confined to one worker. */
    public interface Backend extends Closeable {
        Utterance begin(Control control) throws IOException;
        @Override void close();
    }

    /** Accepts little-endian signed PCM16 samples as Java shorts. */
    public interface Utterance extends Closeable {
        void accept(short[] pcm, int count) throws IOException;
        Result finish() throws IOException;
        @Override void close();
    }

    private Recognition() {}
}
