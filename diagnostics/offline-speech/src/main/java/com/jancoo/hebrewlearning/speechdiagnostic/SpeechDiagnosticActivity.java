package com.jancoo.hebrewlearning.speechdiagnostic;

import android.Manifest;
import android.annotation.TargetApi;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognitionService;
import android.speech.RecognitionSupport;
import android.speech.RecognitionSupportCallback;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.Gravity;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public final class SpeechDiagnosticActivity extends Activity {
    private static final int MICROPHONE_REQUEST = 1;
    private static final int TIMEOUT_MS = 15_000;
    private static final String LANGUAGE = "he-IL";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable attemptTimeout = () -> cancelAttempt("Attempt timed out");
    private final Runnable supportTimeout = this::onSupportTimeout;
    private final BroadcastReceiver networkChanges = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            updateAttemptControls();
            if (!isIsolated()) {
                cancelAttempt("Network isolation changed");
            }
        }
    };

    private final ConnectivityManager.NetworkCallback defaultNetworkChanges =
            new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network network) {
                    cancelAttempt("Default network became available");
                    updateAttemptControls();
                }

                @Override
                public void onLost(Network network) {
                    updateAttemptControls();
                }
            };

    private ConnectivityManager connections;
    private TextView services;
    private TextView model;
    private TextView isolation;
    private TextView result;
    private Button microphone;
    private Button cancel;
    private SpeechRecognizer supportProbe;
    private Attempt attempt;
    private boolean onDeviceAvailable;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        connections = getSystemService(ConnectivityManager.class);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(16 * getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding, padding, padding);

        TextView instructions = addText(content);
        instructions.setText(R.string.instructions);
        isolation = addText(content);
        microphone = addButton(content, R.string.microphone, this::requestAttempt);
        cancel = addButton(content, R.string.cancel, () -> cancelAttempt("Cancelled"));
        result = addText(content);
        result.setText("No attempt yet. Explicit on-device recognition only.");
        result.setTextIsSelectable(true);
        addButton(content, R.string.refresh, this::refreshStatus);
        services = addText(content);
        model = addText(content);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            var bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        setContentView(scroll);
    }

    @Override
    protected void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter(Intent.ACTION_AIRPLANE_MODE_CHANGED);
        filter.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        // This receiver consumes only system state notifications while the activity is visible.
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(networkChanges, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(networkChanges, filter);
        }
        if (connections != null) {
            connections.registerDefaultNetworkCallback(defaultNetworkChanges, handler);
        }
        refreshStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateAttemptControls();
    }

    @Override
    protected void onPause() {
        cancelAttempt("Activity paused");
        super.onPause();
    }

    @Override
    protected void onStop() {
        unregisterReceiver(networkChanges);
        if (connections != null) connections.unregisterNetworkCallback(defaultNetworkChanges);
        closeSupportProbe();
        super.onStop();
    }

    private TextView addText(LinearLayout content) {
        TextView view = new TextView(this);
        view.setTextSize(16);
        view.setGravity(Gravity.START);
        content.addView(view);
        return view;
    }

    private Button addButton(LinearLayout content, int title, Runnable action) {
        Button button = new Button(this);
        button.setText(title);
        button.setOnClickListener(view -> action.run());
        content.addView(button);
        return button;
    }

    private boolean isIsolated() {
        WifiManager wifi = getApplicationContext().getSystemService(WifiManager.class);
        return Settings.Global.getInt(getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) == 1
                && wifi != null && wifi.getWifiState() == WifiManager.WIFI_STATE_DISABLED
                && connections != null && connections.getActiveNetwork() == null;
    }

    private void refreshStatus() {
        closeSupportProbe();
        onDeviceAvailable = SpeechRecognizer.isOnDeviceRecognitionAvailable(this);
        List<String> components = getPackageManager()
                .queryIntentServices(new Intent(RecognitionService.SERVICE_INTERFACE), 0)
                .stream()
                .map(info -> info.serviceInfo.packageName + "/" + info.serviceInfo.name)
                .distinct()
                .sorted()
                .collect(Collectors.toList());
        services.setText("Android API " + Build.VERSION.SDK_INT
                + "\nOn-device service available: " + onDeviceAvailable
                + "\nGeneral recognition available: " + SpeechRecognizer.isRecognitionAvailable(this)
                + "\nVisible recognition services (inventory, binding not reported):\n"
                + (components.isEmpty() ? "None visible" : String.join("\n", components)));
        updateAttemptControls();

        if (!onDeviceAvailable) {
            model.setText("Hebrew model status unavailable: no on-device service.");
        } else if (Build.VERSION.SDK_INT < 33) {
            model.setText("Hebrew model status unavailable: support query requires API 33.");
        } else if (attempt == null) {
            checkHebrewSupport();
        } else {
            model.setText("Finish the attempt, then refresh to check model status.");
        }
    }

    @TargetApi(33)
    private void checkHebrewSupport() {
        model.setText("Checking on-device support for " + LANGUAGE + "…");
        try {
            SpeechRecognizer probe = SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
            supportProbe = probe;
            handler.postDelayed(supportTimeout, TIMEOUT_MS);
            probe.checkRecognitionSupport(recognitionRequest(), getMainExecutor(),
                    new RecognitionSupportCallback() {
                        @Override
                        public void onSupportResult(RecognitionSupport support) {
                            if (supportProbe != probe) return;
                            closeSupportProbe();
                            model.setText(formatSupport(support));
                        }

                        @Override
                        public void onError(int code) {
                            if (supportProbe != probe) return;
                            closeSupportProbe();
                            model.setText("Hebrew model status unknown: " + errorName(code));
                        }
                    });
        } catch (IllegalStateException | SecurityException | UnsupportedOperationException error) {
            closeSupportProbe();
            model.setText("Hebrew model status unknown: " + error.getClass().getSimpleName());
        }
    }

    @TargetApi(33)
    private static String formatSupport(RecognitionSupport support) {
        List<String> installed = support.getInstalledOnDeviceLanguages();
        List<String> pending = support.getPendingOnDeviceLanguages();
        List<String> downloadable = support.getSupportedOnDeviceLanguages();
        List<String> online = support.getOnlineLanguages();
        return "Hebrew locale status: installed " + hebrewTags(installed)
                + ", pending " + hebrewTags(pending)
                + ", downloadable " + hebrewTags(downloadable)
                + ", online " + hebrewTags(online)
                + "\nAll installed: " + installed + "\nAll pending: " + pending
                + "\nAll downloadable: " + downloadable + "\nAll online: " + online;
    }

    private static List<String> hebrewTags(List<String> tags) {
        return tags.stream()
                .filter(tag -> {
                    String language = Locale.forLanguageTag(tag.replace('_', '-')).getLanguage();
                    return language.equals("he") || language.equals("iw");
                })
                .collect(Collectors.toList());
    }

    private void onSupportTimeout() {
        closeSupportProbe();
        model.setText("Hebrew model status unknown: support query timed out.");
    }

    private void closeSupportProbe() {
        handler.removeCallbacks(supportTimeout);
        SpeechRecognizer probe = supportProbe;
        supportProbe = null;
        if (probe != null) probe.destroy();
    }

    private void updateAttemptControls() {
        boolean isolated = isIsolated();
        isolation.setText(isolated ? "Airplane mode on • Wi-Fi off • No active network"
                : "Microphone locked. Enable airplane mode and turn off Wi-Fi.");
        microphone.setEnabled(onDeviceAvailable && isolated && attempt == null);
        cancel.setEnabled(attempt != null);
    }

    private void requestAttempt() {
        if (attempt != null || !onDeviceAvailable || !isIsolated()) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MICROPHONE_REQUEST);
        } else {
            startAttempt();
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code == MICROPHONE_REQUEST) {
            boolean granted = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
            result.setText(granted ? "Permission granted. Tap Microphone to start."
                    : "Microphone permission denied. No attempt started.");
            if (granted) refreshStatus();
        }
    }

    private static Intent recognitionRequest() {
        return new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANGUAGE)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
    }

    private void startAttempt() {
        if (supportProbe != null) {
            closeSupportProbe();
            model.setText("Support query interrupted. Refresh after the attempt.");
        }
        try {
            SpeechRecognizer recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
            attempt = new Attempt(recognizer);
            recognizer.setRecognitionListener(attempt);
            showAttempt(attempt, "Waiting for the on-device service…");
            handler.postDelayed(attemptTimeout, TIMEOUT_MS);
            recognizer.startListening(recognitionRequest());
            updateAttemptControls();
        } catch (IllegalStateException | SecurityException | UnsupportedOperationException error) {
            if (attempt == null) {
                result.setText("On-device factory failed: " + error.getClass().getSimpleName());
            } else {
                cancelAttempt("On-device start failed: " + error.getClass().getSimpleName());
            }
        }
    }

    private void showAttempt(Attempt current, String details) {
        result.setText("Explicit on-device path • " + LANGUAGE + "\n" + details);
    }

    private void cancelAttempt(String reason) {
        if (attempt != null) finishAttempt(attempt, reason, true);
    }

    private void finishAttempt(Attempt current, String outcome, boolean cancelService) {
        if (attempt != current) return;
        if (!cancelService && !isIsolated()) {
            outcome = "Network isolation lost. Result discarded.";
            cancelService = true;
        }

        long now = SystemClock.elapsedRealtime();
        attempt = null;
        handler.removeCallbacks(attemptTimeout);
        try {
            if (cancelService) current.recognizer.cancel();
        } finally {
            current.recognizer.destroy();
        }
        String startToReady = current.readyAt >= 0
                ? elapsed(current.readyAt, current.startedAt) : "Unavailable";
        showAttempt(current, outcome + "\nStart → completion: " + (now - current.startedAt) + " ms"
                + "\nStart → ready: " + startToReady
                + "\nReady → completion: " + elapsed(now, current.readyAt)
                + "\nEnd of speech callback → completion: " + elapsed(now, current.speechEndedAt));
        updateAttemptControls();
    }

    private static String elapsed(long now, long start) {
        return start >= 0 ? (now - start) + " ms" : "Unavailable";
    }

    private static String errorName(int code) {
        String label = switch (code) {
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "NETWORK_TIMEOUT";
            case SpeechRecognizer.ERROR_NETWORK -> "NETWORK";
            case SpeechRecognizer.ERROR_AUDIO -> "AUDIO";
            case SpeechRecognizer.ERROR_SERVER -> "SERVER";
            case SpeechRecognizer.ERROR_CLIENT -> "CLIENT";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "SPEECH_TIMEOUT";
            case SpeechRecognizer.ERROR_NO_MATCH -> "NO_MATCH";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "RECOGNIZER_BUSY";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "INSUFFICIENT_PERMISSIONS";
            case SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "TOO_MANY_REQUESTS";
            case SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> "SERVER_DISCONNECTED";
            case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "LANGUAGE_NOT_SUPPORTED";
            case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "LANGUAGE_UNAVAILABLE";
            case SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT -> "CANNOT_CHECK_SUPPORT";
            case SpeechRecognizer.ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS ->
                    "CANNOT_LISTEN_TO_DOWNLOAD_EVENTS";
            default -> "UNKNOWN";
        };
        return label + " (" + code + ")";
    }

    private final class Attempt implements RecognitionListener {
        private final SpeechRecognizer recognizer;
        private final long startedAt = SystemClock.elapsedRealtime();
        private long readyAt = -1;
        private long speechEndedAt = -1;

        Attempt(SpeechRecognizer recognizer) {
            this.recognizer = recognizer;
        }

        @Override
        public void onReadyForSpeech(Bundle params) {
            if (attempt != this) return;
            readyAt = SystemClock.elapsedRealtime();
            showAttempt(this, "Speak now");
        }

        @Override
        public void onBeginningOfSpeech() {
            if (attempt == this) showAttempt(this, "Listening…");
        }

        @Override
        public void onEndOfSpeech() {
            if (attempt != this) return;
            speechEndedAt = SystemClock.elapsedRealtime();
            showAttempt(this, "Recognizing…");
        }

        @Override
        public void onError(int code) {
            finishAttempt(this, errorName(code), false);
        }

        @Override
        public void onResults(Bundle results) {
            if (attempt != this) return;
            ArrayList<String> texts = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            float[] scores = results.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES);
            StringBuilder output = new StringBuilder("Final alternatives:");
            if (texts == null || texts.isEmpty()) output.append(" none");
            if (texts != null) {
                for (int index = 0; index < texts.size(); index++) {
                    float score = scores != null && index < scores.length ? scores[index] : -1;
                    output.append("\n").append(index + 1).append(". ")
                            .append(texts.get(index)).append(" • raw confidence ")
                            .append(score >= 0 && score <= 1 ? Float.toString(score) : "unavailable");
                }
            }
            finishAttempt(this, output.toString(), false);
        }

        @Override public void onRmsChanged(float rms) {}
        @Override public void onBufferReceived(byte[] buffer) {}
        @Override public void onPartialResults(Bundle results) {}
        @Override public void onEvent(int eventType, Bundle params) {}
    }
}
