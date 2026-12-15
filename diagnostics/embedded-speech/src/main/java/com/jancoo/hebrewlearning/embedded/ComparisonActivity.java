package com.jancoo.hebrewlearning.embedded;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import com.jancoo.hebrewlearning.asr.Recognition;
import com.jancoo.hebrewlearning.asr.RecognitionSession;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@SuppressLint("SetTextI18n") // This diagnostic screen is intentionally Russian-only.
public final class ComparisonActivity extends Activity {
    private static final int MICROPHONE_REQUEST = 7;
    private enum State { LOADING, READY, STARTING, RECORDING, DECODING, FAILED }

    private final int ink = Color.rgb(25, 39, 53);
    private final int accent = Color.rgb(27, 86, 108);
    private RecognitionSession session;
    private GuidedReport report;
    private Recognition.Kind kind = Recognition.Kind.WHISPER;
    private State state = State.FAILED;
    private boolean visible;
    private boolean guided;
    private String problem = "";
    private Spinner engines;
    private List<Recognition.Kind> availableEngines;
    private TextView status;
    private TextView transcript;
    private TextView latency;
    private TextView fixtureText;
    private TextView fixtureSpeech;
    private TextView details;
    private Button microphone;
    private Button selfTest;
    private TextView microphoneLevelLabel;
    private ProgressBar microphoneLevel;
    private Button cancel;
    private Button guide;
    private Button detailsToggle;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        session = new RecognitionSession(this);
        try {
            report = GuidedReport.get(this);
        } catch (IOException | RuntimeException error) {
            problem = "Не удалось открыть задания проверки";
        }
        availableEngines = packagedEngines();
        kind = availableEngines.get(0);
        if (saved != null) {
            Recognition.Kind restored = Recognition.Kind.values()[saved.getInt("engine")];
            if (availableEngines.contains(restored)) kind = restored;
            guided = saved.getBoolean("guided");
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.rgb(244, 248, 249));
        scroll.setFillViewport(true);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            applyInsets(view, insets);
            return insets;
        });
        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(22), dp(20), dp(22), dp(26));
        sheet.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        scroll.addView(sheet);
        setContentView(scroll);

        TextView title = label(27, "Распознавание иврита");
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        add(sheet, title, 0, -2);

        if (availableEngines.size() == 1) {
            add(sheet, label(16, engineLabel(kind)), 8, -2);
        } else {
            addEngineSelector(sheet);
        }

        status = label(15, "");
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(sheet, status, 8, -2);

        microphone = new Button(this);
        microphone.setAllCaps(false);
        microphone.setTextSize(19);
        microphone.setBackgroundTintList(ColorStateList.valueOf(accent));
        microphone.setTextColor(Color.WHITE);
        microphone.setOnClickListener(view -> microphoneAction());
        add(sheet, microphone, 14, 64);

        microphoneLevelLabel = label(13, "Уровень микрофона");
        add(sheet, microphoneLevelLabel, 6, -2);
        microphoneLevel = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        microphoneLevel.setMax(100);
        microphoneLevel.setProgressTintList(ColorStateList.valueOf(accent));
        microphoneLevel.setContentDescription("Уровень микрофона");
        add(sheet, microphoneLevel, 2, 12);

        cancel = button("Отмена", () -> {
            if (report != null) report.event("CANCEL | " + kind + " | user");
            session.cancelAttempt();
            state = State.READY;
            problem = "Попытка отменена";
            update();
        });
        add(sheet, cancel, 2, 48);

        transcript = label(32, "");
        transcript.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        transcript.setTextDirection(View.TEXT_DIRECTION_RTL);
        transcript.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        transcript.setTextIsSelectable(true);
        transcript.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        transcript.setMinHeight(dp(56));
        add(sheet, transcript, 14, -2);

        latency = label(15, "");
        add(sheet, latency, 4, -2);
        guide = button("", () -> {
            guided = !guided;
            update();
        });
        add(sheet, guide, 14, 48);
        selfTest = button("Самопроверка без микрофона", this::runSelfTest);
        add(sheet, selfTest, 3, 48);
        fixtureText = label(16, "");
        add(sheet, fixtureText, 6, -2);
        fixtureSpeech = label(24, "");
        fixtureSpeech.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        fixtureSpeech.setTextDirection(View.TEXT_DIRECTION_RTL);
        fixtureSpeech.setGravity(Gravity.START);
        add(sheet, fixtureSpeech, 4, -2);

        add(sheet, button("Копировать полный отчёт", () -> {
            if (report == null) {
                Toast.makeText(this, "Отчёт недоступен", Toast.LENGTH_SHORT).show();
                return;
            }
            ClipboardManager clipboard = getSystemService(ClipboardManager.class);
            clipboard.setPrimaryClip(ClipData.newPlainText("HEB-07C", report.format(this, availableEngines)));
            if (Build.VERSION.SDK_INT < 33) {
                Toast.makeText(this, "Отчёт скопирован", Toast.LENGTH_SHORT).show();
            }
        }), 16, 48);

        detailsToggle = button("Показать диагностику", () -> {
            boolean show = details.getVisibility() != View.VISIBLE;
            details.setVisibility(show ? View.VISIBLE : View.GONE);
            detailsToggle.setText(show ? "Скрыть диагностику" : "Показать диагностику");
            if (show) fillDetails();
        });
        add(sheet, detailsToggle, 3, 48);
        details = label(12, "");
        details.setTextIsSelectable(true);
        details.setVisibility(View.GONE);
        add(sheet, details, 6, -2);

        update();
    }

    private List<Recognition.Kind> packagedEngines() {
        List<Recognition.Kind> result = new ArrayList<>();
        try {
            if (hasAssetDirectory("models/whisper")) result.add(Recognition.Kind.WHISPER);
            if (hasAssetDirectory("models/zipformer")) result.add(Recognition.Kind.ZIPFORMER);
        } catch (IOException ignored) {
            // Loading reports an unavailable model when the bundle cannot be inspected.
        }
        if (result.isEmpty()) result.add(Recognition.Kind.ZIPFORMER);
        return result;
    }

    private boolean hasAssetDirectory(String path) throws IOException {
        String[] files = getAssets().list(path);
        return files != null && files.length != 0;
    }

    private static String engineLabel(Recognition.Kind engine) {
        return engine == Recognition.Kind.ZIPFORMER ? "Zipformer2 INT8" : "Whisper Turbo";
    }

    private void addEngineSelector(LinearLayout sheet) {
        List<String> choices = new ArrayList<>();
        for (Recognition.Kind engine : availableEngines) choices.add(engineLabel(engine));
        engines = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, choices);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        engines.setAdapter(adapter);
        engines.setSelection(availableEngines.indexOf(kind));
        engines.setContentDescription("Движок распознавания");
        engines.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int index, long id) {
                Recognition.Kind selected = availableEngines.get(index);
                if (selected == kind) return;
                kind = selected;
                if (visible) load();
            }

            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        add(sheet, engines, 12, 48);
    }

    @Override protected void onStart() {
        super.onStart();
        visible = true;
        load();
    }

    @Override protected void onStop() {
        visible = false;
        if (isTrial() && report != null) report.event("CANCEL | " + kind + " | background");
        session.unload();
        super.onStop();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("engine", kind.ordinal());
        state.putBoolean("guided", guided);
        super.onSaveInstanceState(state);
    }

    private void load() {
        state = State.LOADING;
        transcript.setText("");
        latency.setText("");
        update();
        Recognition.Kind selected = kind;
        session.load(selected, loaded -> {
            if (report != null) report.model(selected, loaded);
            state = loaded.failure == null ? State.READY : State.FAILED;
            problem = loaded.failure == null ? "" : message(loaded.failure);
            if (state == State.READY) latency.setText("Загрузка модели · " + loaded.elapsedMs + " мс");
            fillDetails();
            update();
        });
    }

    private void microphoneAction() {
        if (state == State.RECORDING) {
            session.stopRecording();
            state = State.DECODING;
            update();
        } else if (state == State.FAILED) {
            load();
        } else if (state == State.READY) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                startTrial();
            } else {
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MICROPHONE_REQUEST);
            }
        }
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(requestCode, permissions, grants);
        if (requestCode != MICROPHONE_REQUEST) return;
        if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) {
            if (visible && state == State.READY) startTrial();
        } else {
            if (report != null) report.event("PERMISSION | denied");
            problem = "Разреши доступ к микрофону в настройках приложения";
            update();
        }
    }

    private void startTrial() {
        Recognition.Kind selected = kind;
        GuidedReport.Fixture fixture = guided && report != null ? report.current(kind) : null;
        if (guided && fixture == null) return;
        state = State.STARTING;
        problem = "";
        transcript.setText("");
        latency.setText("");
        update();
        session.record(() -> {
            state = State.RECORDING;
            update();
        }, () -> {
            state = State.DECODING;
            update();
        }, level -> {
            if (state == State.RECORDING) microphoneLevel.setProgress(level);
        }, trial -> {
            if (report != null) report.trial(selected, fixture, trial);
            state = State.READY;
            problem = trial.result.status == Recognition.Status.TRANSCRIPT ? "" : message(trial.result.status);
            transcript.setText(trial.result.text);
            latency.setText(trial.elapsedMs >= 0 ? "После остановки · " + trial.elapsedMs + " мс" : "");
            fillDetails();
            update();
        });
    }

    private void runSelfTest() {
        state = State.DECODING;
        problem = "";
        transcript.setText("");
        latency.setText("");
        update();
        session.selfTest(results -> {
            int passed = 0;
            for (String line : results) {
                if (report != null) report.event(line);
                if (line.contains(" | PASS | ")) passed++;
            }
            state = State.READY;
            problem = "Самопроверка · совпало " + passed + " из " + results.size();
            details.setVisibility(View.VISIBLE);
            detailsToggle.setText("Скрыть диагностику");
            if (report == null) details.setText(String.join("\n", results));
            else fillDetails();
            update();
        });
    }

    private void update() {
        String label;
        String action;
        switch (state) {
            case LOADING: label = "Загрузка модели…"; action = "Говорить"; break;
            case STARTING: label = "Подключение микрофона…"; action = "Говорить"; break;
            case RECORDING: label = "Слушаю…"; action = "Остановить запись"; break;
            case DECODING: label = "Распознаю…"; action = "Распознаю…"; break;
            case FAILED: label = problem; action = "Загрузить повторно"; break;
            default: label = problem.isEmpty() ? "Модель готова" : problem; action = "Говорить";
        }
        status.setText(label);
        microphone.setText(action);
        GuidedReport.Fixture fixture = guided && report != null ? report.current(kind) : null;
        microphone.setEnabled(state == State.RECORDING || state == State.FAILED
                || state == State.READY && (!guided || fixture != null));
        boolean recording = state == State.RECORDING;
        microphoneLevelLabel.setVisibility(recording ? View.VISIBLE : View.GONE);
        microphoneLevel.setVisibility(recording ? View.VISIBLE : View.GONE);
        if (!recording) microphoneLevel.setProgress(0);
        selfTest.setVisibility(kind == Recognition.Kind.ZIPFORMER ? View.VISIBLE : View.GONE);
        selfTest.setEnabled(state == State.READY);
        if (engines != null) engines.setEnabled(!isTrial());
        guide.setText(guided ? "Выйти из проверки" : "Начать проверку HEB-07A");
        guide.setEnabled(!isTrial() && report != null);
        cancel.setVisibility(isTrial() ? View.VISIBLE : View.GONE);
        fixtureText.setVisibility(guided ? View.VISIBLE : View.GONE);
        fixtureSpeech.setVisibility(fixture != null && fixture.id.startsWith("X") ? View.VISIBLE : View.GONE);
        if (fixture != null) {
            fixtureText.setText("Круг " + report.round(kind) + "/" + GuidedReport.ROUNDS
                    + " · " + (report.step(kind) + 1) + "/" + report.total() + "\n" + fixture.cue);
            fixtureSpeech.setText(fixture.spoken);
        } else if (guided) {
            fixtureText.setText("Проверка для этого движка завершена");
        }
    }

    private boolean isTrial() {
        return state == State.STARTING || state == State.RECORDING || state == State.DECODING;
    }

    private void fillDetails() {
        if (details.getVisibility() == View.VISIBLE && report != null) details.setText(report.format(this, availableEngines));
    }

    private static String message(Recognition.Status status) {
        switch (status) {
            case NO_SPEECH: return "Речь не распознана. Попробуй ещё раз.";
            case MICROPHONE_SILENCE: return "Микрофон не передал звук. Проверь доступ и маршрут.";
            case INSUFFICIENT_SIGNAL: return "Слишком мало сигнала для оценки ответа.";
            case EMPTY_DECODER_OUTPUT: return "Звук записан, но Zipformer не вернул текст.";
            case UNRELIABLE: return "Ответ распознан неуверенно. Попробуй ещё раз.";
            case MODEL_MISSING: return "В этом APK нет выбранной модели.";
            case MODEL_CORRUPT: return "Файлы модели повреждены.";
            case TIMEOUT: return "Истекло время ожидания. Попробуй ещё раз.";
            case CANCELLED: return "Попытка отменена.";
            case MICROPHONE: return "Микрофон недоступен.";
            default: return "Ошибка движка. Подробности в диагностике.";
        }
    }

    @SuppressWarnings("deprecation")
    private static void applyInsets(View view, WindowInsets insets) {
        if (Build.VERSION.SDK_INT >= 30) {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
        } else {
            view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
        }
    }

    private Button button(String text, Runnable click) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(text);
        button.setOnClickListener(view -> click.run());
        return button;
    }

    private TextView label(int size, String value) {
        TextView text = new TextView(this);
        text.setTextColor(ink);
        text.setTextSize(size);
        text.setText(value);
        return text;
    }

    private void add(LinearLayout parent, View child, int gap, int height) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, height < 0 ? height : dp(height));
        params.topMargin = dp(gap);
        parent.addView(child, params);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
