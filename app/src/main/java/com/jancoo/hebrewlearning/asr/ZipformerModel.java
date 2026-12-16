package com.jancoo.hebrewlearning.asr;

import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Owns the recognizer. All operations run on the same process speech worker. */
final class ZipformerModel {
    interface Loader {
        Recognition.Backend load() throws IOException;
    }

    private final Loader loader;
    private final Consumer<String> diagnostics;
    private Recognition.Backend loaded;
    private int initializations;
    private String loadReason = "first_use_in_process";

    ZipformerModel(Loader loader, Consumer<String> diagnostics) {
        this.loader = loader;
        this.diagnostics = diagnostics;
    }

    Recognition.Backend acquire(Recognition.Control attempt) throws IOException {
        if (attempt.cancelled()) return null;
        if (loaded != null) {
            diagnostics.accept("model=warm_reuse init_count=" + initializations);
            return loaded;
        }

        // Initialization belongs to the process. If a recording is cancelled during
        // initialization, retain the model and let the next attempt use it.
        long started = System.nanoTime();
        int number = ++initializations;
        String reason = loadReason;
        try {
            loaded = loader.load();
        } catch (IOException | RuntimeException | LinkageError failure) {
            loadReason = "retry_after_init_failure";
            diagnostics.accept("model=init_failed reason=" + reason + " init_count=" + number
                    + " init_ms=" + elapsedMs(started) + " error=" + failure.getClass().getSimpleName());
            throw failure;
        }
        diagnostics.accept("model=initialized reason=" + reason + " init_count=" + number
                + " init_ms=" + elapsedMs(started));
        return attempt.cancelled() ? null : loaded;
    }

    int initializations() { return initializations; }

    void release(String reason) {
        if (loaded == null) return;
        Recognition.Backend old = loaded;
        loaded = null;
        loadReason = reason;
        try {
            old.close();
        } finally {
            diagnostics.accept("model=released reason=" + reason + " init_count=" + initializations);
        }
    }

    private static long elapsedMs(long started) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    }
}
