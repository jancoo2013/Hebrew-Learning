package com.jancoo.hebrewlearning

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jancoo.hebrewlearning.adaptive.*
import com.jancoo.hebrewlearning.asr.AnswerAssessment
import com.jancoo.hebrewlearning.asr.AnswerAssessment.SpokenOutcome
import com.jancoo.hebrewlearning.asr.SpeechAttempt
import com.jancoo.hebrewlearning.asr.Recognition
import com.jancoo.hebrewlearning.data.VocabularyEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.random.Random

@Composable
internal fun AssessmentScreen(
    entries: List<VocabularyEntry>,
    speech: SpeechAttempt,
    canRecord: () -> Boolean,
    difficultyBands: Map<String, Int>,
    runtime: RootRuntime? = null,
) {
    if (entries.isEmpty()) { Text("Нет слов для проверки"); return }
    val context = LocalContext.current
    val store = remember(context.applicationContext) { ProgressStore(context.applicationContext) }
    val byId = remember(entries) { entries.associateBy { it.id } }
    val catalogIds = remember(entries) { entries.map { it.id }.toSet() }
    // Full recognition bank is independent of the five-question placement test.
    val legacyBank = remember(entries) { RecognitionBank.questions(entries) }
    val choiceIds = remember(entries, runtime) { runtime?.bank?.items?.keys ?: legacyBank.keys }
    val recallIds = remember(entries, runtime) {
        runtime?.bank?.capabilities?.filterValues { it.recall }?.keys ?: SpokenPromptEligibility.ids(entries)
    }
    fun contextPrompt(id: String) = runtime?.bank?.items?.get(id)?.mode == RootExerciseMode.CONTEXT_RECOGNITION
    fun safeHistory(history: List<Evidence>) = history.filter {
        !contextPrompt(it.wordId) || (it.skill == Skill.RECOGNITION && it.prompt == Prompt.CONTEXT)
    }
    val difficultyStore = remember(context.applicationContext) { SharedDifficultyStore(context.applicationContext) }
    var shared by remember { mutableStateOf<DifficultyState?>(null) }
    var manualRequest by rememberSaveable { mutableStateOf<Int?>(null) }
    var plannedBand by rememberSaveable { mutableIntStateOf(0) }
    fun difficultyFor(band: Int) = difficultyBands.takeIf { it.isNotEmpty() }?.let {
        NewWordDifficulty(it, band, fixedTarget = band)
    }
    var keys by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var session by rememberSaveable { mutableStateOf(UUID.randomUUID().toString()) }
    var lastWord by rememberSaveable { mutableStateOf<String?>(null) }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingAt by rememberSaveable { mutableLongStateOf(0L) }
    var retry by rememberSaveable { mutableIntStateOf(0) }
    var error by remember { mutableStateOf(false) }
    var summary by remember(session) { mutableStateOf<Pair<List<Evidence>, List<Evidence>>?>(null) }
    LaunchedEffect(retry, manualRequest) {
        val requested = manualRequest
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                if (requested == null) difficultyStore.load(difficultyBands)
                else difficultyStore.manual(difficultyBands, requested)
            }
        }
        if (loaded.isSuccess) {
            shared = loaded.getOrThrow()
            manualRequest = null
        } else error = true
    }
    LaunchedEffect(session, index, keys.size, retry, shared?.band, manualRequest) {
        if (shared == null || manualRequest != null) return@LaunchedEffect
        if (keys.isNotEmpty() && index >= keys.size) {
            val data = withContext(Dispatchers.IO) {
                runCatching {
                    val history = store.read()
                    val current = store.readSession(session)
                    val next = difficultyStore.afterAssessment(difficultyBands, history)
                    Triple(current, history, next)
                }
            }
            if (data.isSuccess) {
                val (current, history, next) = data.getOrThrow()
                shared = next
                summary = current to history
            } else error = true
        }
    }
    LaunchedEffect(session, retry, shared?.band, manualRequest) {
        val level = shared?.band ?: return@LaunchedEffect
        if (manualRequest != null) return@LaunchedEffect
        if (keys.isEmpty()) {
            val planned = withContext(Dispatchers.IO) {
                runCatching {
                    val history = store.read()
                    val now = System.currentTimeMillis()
                    val ready = StoryReadiness.refresh(context, catalogIds, history)
                    AssessmentPlanner.plan(
                        entries.map { it.id }, choiceIds, safeHistory(history), difficultyBands.filterValues { it == level }.keys,
                        now, lastWord, difficultyFor(level), recallIds,
                        StoryPolicy.focus(catalogIds, history, ready, now),
                    )
                }
            }
            if (planned.isSuccess) {
                val tasks = planned.getOrThrow()
                if (tasks.isEmpty()) error = true
                else {
                    plannedBand = level
                    keys = ArrayList(tasks.map { it.key })
                }
            } else error = true
        }
    }
    val task = keys.getOrNull(index)?.let { ReviewTask.fromKey(it) }?.let { saved ->
        // Older saved queues may contain context-free prompts that are no longer eligible.
        if (saved.skill == Skill.RECALL && saved.wordId !in recallIds && saved.wordId in choiceIds &&
            (pending == null || pending == Outcome.CORRECT.name || pending == Outcome.INCORRECT.name)) {
            saved.copy(skill = Skill.RECOGNITION)
        } else saved
    }
    val entry = task?.let { byId[it.wordId] }
    LaunchedEffect(session, index, pending, retry, shared?.band, manualRequest) {
        val level = shared?.band ?: return@LaunchedEffect
        if (manualRequest != null) return@LaunchedEffect
        val value = pending ?: return@LaunchedEffect
        val current = task ?: return@LaunchedEffect
        val outcome = Outcome.valueOf(value)
        val event = Evidence(current.wordId, current.skill,
            if (current.skill == Skill.RECOGNITION) {
                if (contextPrompt(current.wordId)) Prompt.CONTEXT else Prompt.TEXT_CHOICE
            } else Prompt.RUSSIAN_TO_HEBREW,
            pendingAt, outcome, if (outcome == Outcome.REVEALED) 2 else 0)
        val receipt = session + "-" + index
        val prefix = keys.take(index + 1)
        val remaining = keys.size - prefix.size
        val shouldReplan = plannedBand != level && remaining > 0
        val saved = withContext(Dispatchers.IO) {
            runCatching {
                check(store.appendOnce(receipt, event))
                val history = store.read()
                val now = System.currentTimeMillis()
                val ready = StoryReadiness.refresh(context, catalogIds, history)
                if (shouldReplan) {
                    val used = prefix.map { ReviewTask.fromKey(it).wordId }.toSet()
                    val available = entries.map { it.id }.filterNot { it in used }
                    val next = AssessmentPlanner.plan(
                        available, choiceIds, safeHistory(history), difficultyBands.filterValues { it == level }.keys,
                        now, current.wordId, difficultyFor(level), recallIds,
                        StoryPolicy.focus(catalogIds, history, ready, now),
                    ).take(remaining)
                    check(next.size == remaining) { "Not enough eligible tasks to preserve session length" }
                    ArrayList(prefix + next.map { it.key })
                } else null
            }
        }
        if (saved.isSuccess) {
            saved.getOrThrow()?.let { keys = it }
            plannedBand = level
            lastWord = current.wordId
            pending = null
            index++
        } else error = true
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (error) {
            Text("Не удалось прочитать или сохранить учебный прогресс. Данные не сброшены.")
            Button(onClick = { error = false; retry++ }) { Text("Повторить") }
            return@Column
        }
        if (shared == null || keys.isEmpty() || pending != null) {
            CircularProgressIndicator()
            Text(if (pending == null) "Подбираем задания…" else "Сохраняем результат…")
            return@Column
        }
        if (index >= keys.size) {
            Text("Проверка завершена", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            val data = summary
            if (data == null) {
                CircularProgressIndicator()
                Text("Загружаем сохранённые результаты…")
                return@Column
            }
            val (current, history) = data
            DesignPanel {
                Text("Текущая сложность: " + shared!!.band + " из 6",
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Уровень сохранён для обучения и следующей проверки.", style = MaterialTheme.typography.bodySmall)
            }
            val correct = current.count { it.outcome == Outcome.CORRECT }
            val incorrect = current.count { it.outcome == Outcome.INCORRECT }
            val matched = current.count { it.outcome == Outcome.ASR_MATCH }
            val revealed = current.count { it.outcome == Outcome.REVEALED }
            val skipped = current.count { it.outcome == Outcome.SKIPPED }
            val technical = current.count { it.outcome == Outcome.TECHNICAL_RETRY }
            DesignPanel {
                Text("Сохранено результатов: " + current.size + " из " + keys.size, fontWeight = FontWeight.SemiBold)
                LessonProgress(keys.size - 1, keys.size)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(correct.toString(), color = Color(0xFF269E58), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text("Верных переводов", style = MaterialTheme.typography.bodySmall)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(incorrect.toString(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text("Ошибок перевода", style = MaterialTheme.typography.bodySmall)
                    }
                }
                HorizontalDivider()
                Text("Устные ответы: совпадений " + matched)
                Text("Ответ открыт: " + revealed + " · Пропущено: " + skipped)
                Text("Распознавание не подтвердило ответ: " + technical)
            }
            val weak = current.filter { it.outcome == Outcome.INCORRECT || it.outcome == Outcome.REVEALED }
                .mapNotNull { byId[it.wordId] }.distinctBy { it.id }
            if (weak.isNotEmpty()) {
                DesignPanel(accent = MaterialTheme.colorScheme.error) {
                    Text("Слова для повторения", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    weak.forEach { item -> Text(item.hebrew + " — " + item.translation) }
                }
            }
            DesignPanel {
                Text("Общий прогресс", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Сохранено ответов за всё время: " + history.size)
                Text("Слов с оценкой знания: " + history.filter {
                    it.outcome == Outcome.CORRECT || it.outcome == Outcome.INCORRECT || it.outcome == Outcome.REVEALED
                }.map { it.wordId }.distinct().size + " из " + entries.size)
                Text("Распознанные устные ответы учитываются отдельно и не подтверждают качество произношения.",
                    style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = { keys = arrayListOf(); index = 0; session = UUID.randomUUID().toString() },
                modifier = Modifier.fillMaxWidth()) { Text("Новая проверка") }
            return@Column
        }
        if (entry == null || task == null) { Text("Слово недоступно"); return@Column }
        val finish: (Outcome) -> Unit = { outcome ->
            if (pending == null) {
                speech.cancel()
                pendingAt = System.currentTimeMillis()
                pending = outcome.name
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LessonProgress(index, keys.size, continuous = true)
                Text("Автоматическая адаптация включена", style = MaterialTheme.typography.bodySmall)
                if (manualRequest != null) Text("Сохраняем уровень…", style = MaterialTheme.typography.bodySmall)
                else if (plannedBand != shared!!.band) Text("Новый уровень применяется со следующего задания.", style = MaterialTheme.typography.bodySmall)
                else Text("Измени сложность колёсиком при необходимости.", style = MaterialTheme.typography.bodySmall)
            }
            DifficultyWheel(shared!!.band, manualRequest == null && difficultyBands.isNotEmpty(),
                onChange = { requested -> if (manualRequest == null) manualRequest = requested }, compact = true)
        }
        key(session, index) {
            val question = legacyBank[entry.id]
            if (task.skill == Skill.RECOGNITION && runtime != null) {
                val mode = if (contextPrompt(entry.id)) RootExerciseMode.CONTEXT_RECOGNITION else RootExerciseMode.FORWARD
                val rootQuestion = runtime.bank.choice(entry.id, mode, session.hashCode().toLong() + index)
                if (rootQuestion != null) RootChoiceContent(rootQuestion, finish)
                else Text("Тип задания недоступен")
            } else if (task.skill == Skill.RECOGNITION && question != null) {
                RecognitionQuestion(entry, question, session.hashCode() + index, finish)
            } else if (task.skill == Skill.RECALL && entry.id in recallIds) {
                RecallQuestion(entry, speech, canRecord, finish)
            } else Text("Тип задания недоступен")
        }
    }
}

@Composable
internal fun RecognitionQuestion(entry: VocabularyEntry, question: PlacementQuestion, seed: Int, finish: (Outcome) -> Unit) {
    val correct = question.options[question.correct]
    val options = remember(question, seed) { question.options.shuffled(Random(seed)) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    Text("Выбери перевод", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    // No illustration, transliteration or other answer clue before selection.
    ReferenceWordPrompt(entry.hebrew)
    options.forEach { option ->
        DesignAnswer(option, option == selected, option == correct, selected != null) {
            if (selected == null) selected = option
        }
    }
    if (selected != null) {
        Text(if (selected == correct) "Правильно" else "Правильный ответ: " + correct)
        LaunchedEffect(selected) {
            kotlinx.coroutines.delay(2000L)
            finish(if (selected == correct) Outcome.CORRECT else Outcome.INCORRECT)
        }
    } else OutlinedButton(onClick = { finish(Outcome.SKIPPED) }) { Text("Пропустить") }
}

@Composable
internal fun RecallQuestion(entry: VocabularyEntry, speech: SpeechAttempt, canRecord: () -> Boolean, finish: (Outcome) -> Unit) {
    var state by remember { mutableStateOf<SpeechAttempt.State?>(null) }
    var attempts by rememberSaveable { mutableIntStateOf(0) }
    var matched by rememberSaveable { mutableStateOf(false) }
    var uncertain by rememberSaveable { mutableStateOf(false) }
    var revealed by rememberSaveable { mutableStateOf(false) }
    var pendingPermission by remember { mutableStateOf(false) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var manualStop by rememberSaveable { mutableStateOf(false) }
    var showMeasurements by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val approved = remember(entry) { setOfNotNull(entry.hebrew, entry.hebrewWithNiqqud) + entry.validatedSpokenAnswers }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pendingPermission = false; denied = !granted
        if (!granted) uncertain = true
        if (granted && canRecord() && !revealed && !matched) speech.startAssessment(!manualStop)
    }
    DisposableEffect(speech, entry.id) {
        speech.observe { updated ->
            if (updated.phase == SpeechAttempt.Phase.FINISHED && state?.phase != SpeechAttempt.Phase.FINISHED) {
                matched = updated.result?.let { AnswerAssessment.spokenOutcome(it, approved) } == SpokenOutcome.MATCH
                // A silent/failed decoder result does not consume a knowledge attempt.
                if (updated.result?.status == Recognition.Status.TRANSCRIPT && !updated.result?.text.isNullOrBlank()) attempts++
                if (!matched) uncertain = true
            }
            state = updated
        }
        onDispose { speech.detach() }
    }
    val phase = state?.phase ?: SpeechAttempt.Phase.IDLE
    val busy = phase == SpeechAttempt.Phase.LOADING || phase == SpeechAttempt.Phase.RECORDING || phase == SpeechAttempt.Phase.RECOGNIZING
    Text(stringResource(R.string.assessment_prompt), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    ReferenceWordPrompt(entry.translation)
    val message = when (phase) {
        SpeechAttempt.Phase.LOADING -> "Подготовка микрофона"
        SpeechAttempt.Phase.RECORDING -> "Идёт запись"
        SpeechAttempt.Phase.RECOGNIZING -> "Распознаём речь"
        else -> when {
            matched -> "Распознанный ответ совпал. Это не оценка произношения."
            denied -> "Микрофон недоступен. Можно открыть ответ."
            uncertain -> when (state?.result?.status) {
                Recognition.Status.NO_SPEECH, Recognition.Status.MICROPHONE_SILENCE,
                Recognition.Status.INSUFFICIENT_SIGNAL -> "Речь не обнаружена или сигнал слишком слабый. Можно повторить запись."
                Recognition.Status.EMPTY_DECODER_OUTPUT -> "Запись не распознана: декодер не вернул текст. Можно повторить."
                Recognition.Status.MICROPHONE -> "Не удалось получить звук с микрофона. Можно повторить."
                Recognition.Status.TIMEOUT -> "Время распознавания истекло. Можно повторить."
                Recognition.Status.ENGINE_ERROR, Recognition.Status.MODEL_MISSING,
                Recognition.Status.MODEL_CORRUPT -> "Ошибка распознавания. Можно повторить."
                else -> "Ответ не подтверждён. Ошибка знания не засчитывается."
            }
            else -> null
        }
    }
    if (message != null) DesignPanel(accent = if (matched) Color(0xFF269E58) else MaterialTheme.colorScheme.primary) {
        Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
    state?.result?.text?.takeIf { it.isNotBlank() }?.let { HebrewText(it, Modifier.fillMaxWidth(), 20) }
    if (!busy && !matched && !revealed) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Checkbox(checked = manualStop, onCheckedChange = { manualStop = it }, enabled = !pendingPermission)
            Text("Останавливать запись вручную")
        }
    }
    when {
        phase == SpeechAttempt.Phase.RECORDING -> ReferenceMic("Остановить запись", recording = true, onClick = speech::stop)
        busy -> CircularProgressIndicator()
        !matched && !revealed && attempts < AnswerAssessment.MAX_SPOKEN_ATTEMPTS ->
            ReferenceMic(label = if (attempts == 0) "Записать ответ" else "Повторить запись",
                enabled = !pendingPermission && state?.playing != true, onClick = {
                denied = false
                if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    if (canRecord()) speech.startAssessment(!manualStop)
                } else { pendingPermission = true; permission.launch(Manifest.permission.RECORD_AUDIO) }
            })
    }
    RecordingPlayback(speech, state, alwaysVisible = true)
    if (phase == SpeechAttempt.Phase.FINISHED && state?.hasRecording != true) {
        Text("Аудиозапись не получена. Прослушивать нечего.", style = MaterialTheme.typography.bodySmall)
    }
    val measurements = state?.measurements.orEmpty()
    if (measurements.isNotEmpty()) {
        TextButton(onClick = { showMeasurements = !showMeasurements }) {
            Text(if (showMeasurements) "Скрыть диагностику" else "Диагностика записи")
        }
        if (showMeasurements) Text(measurements.replace(" | ", "\n"), style = MaterialTheme.typography.bodySmall)
    }
    if (busy) OutlinedButton(onClick = speech::cancel) { Text("Отменить") }
    else if (!pendingPermission) {
        when {
            matched -> Button(onClick = { finish(Outcome.ASR_MATCH) }, modifier = Modifier.fillMaxWidth()) { Text("Следующее задание") }
            revealed -> {
                DesignPanel {
                    HebrewText(entry.hebrewWithNiqqud ?: entry.hebrew, Modifier.fillMaxWidth(), 30)
                    Text(entry.pronunciation, Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                }
                Button(onClick = { finish(if (uncertain) Outcome.TECHNICAL_RETRY else Outcome.REVEALED) },
                    modifier = Modifier.fillMaxWidth()) { Text("Следующее задание") }
            }
            else -> {
                Text("Аудиоподсказка пока недоступна", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { speech.stopPlayback(); revealed = true }) { Text("Показать ответ") }
                OutlinedButton(onClick = { finish(if (uncertain) Outcome.TECHNICAL_RETRY else Outcome.SKIPPED) }) { Text("Пропустить") }
            }
        }
    }
}
