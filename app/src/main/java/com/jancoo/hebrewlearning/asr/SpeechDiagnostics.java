package com.jancoo.hebrewlearning.asr;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.Debug;
import android.util.Log;

final class SpeechDiagnostics {
    private static final String TAG = "HebrewSpeech";
    private final boolean enabled;

    SpeechDiagnostics(Context context) {
        enabled = (context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
    }

    boolean enabled() { return enabled; }

    void event(String message) {
        if (enabled) Log.i(TAG, message);
    }

    void withMemory(String message) {
        if (!enabled) return;
        Runtime runtime = Runtime.getRuntime();
        Log.i(TAG, message + " process_pss_kib=" + Debug.getPss()
                + " java_heap_kib=" + (runtime.totalMemory() - runtime.freeMemory()) / 1024
                + " native_heap_kib=" + Debug.getNativeHeapAllocatedSize() / 1024);
    }
}
