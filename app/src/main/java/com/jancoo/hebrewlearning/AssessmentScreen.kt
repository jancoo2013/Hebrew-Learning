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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
    if (entries.isEmpty()) { UiText("Нет слов для проверки"); return }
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
            UiText("Не удалось прочитать или сохранить учебный прогресс. Данные не сброшены.")
            ReferenceButton(onClick = { error = false; retry++ }) { UiText("Повторить") }
            return@Column
        }
        if (shared == null || keys.isEmpty() || pending != null) {
            CircularProgressIndicator()
            UiText(if (pending == null) "Подбираем задания…" else "Сохраняем результат…")
            return@Column
        }
        if (index >= keys.size) {
            UiText("Проверка завершена", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Normal)
            val data = summary
            if (data == null) {
                CircularProgressIndicator()
                UiText("Загружаем сохранённые результаты…")
                return@Column
            }
            val (current, history) = data
            DesignPanel(neutral = true) {
                UiText("Текущая сложность: " + courseLevelForBand(shared!!.band) + " из 3",
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Normal)
                UiText("Уровень сохранён для обучения и следующей проверки.", style = MaterialTheme.typography.bodySmall)
            }
            val counts = assessmentDisplayCounts(current)
            val correct = counts.correctTranslation
            val incorrect = counts.wrongTranslation
            val matched = current.count { it.outcome == Outcome.ASR_MATCH }
            val revealed = current.count { it.outcome == Outcome.REVEALED }
            val skipped = current.count { it.outcome == Outcome.SKIPPED }
            val technical = current.count { it.outcome == Outcome.TECHNICAL_RETRY }
            DesignPanel(neutral = true) {
                UiText("Сохранено результатов: " + current.size + " из " + keys.size, fontWeight = FontWeight.Normal)
                LessonProgress(keys.size - 1, keys.size)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        UiText(correct.toString(), color = Color(0xFF269E58), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Normal)
                        UiText("Верных переводов", style = MaterialTheme.typography.bodySmall)
                    }
                    Column(Modifier.weight(1f)) {
                        UiText(incorrect.toString(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Normal)
                        UiText("Ошибок перевода", style = MaterialTheme.typography.bodySmall)
                    }
                }
                HorizontalDivider()
                UiText("Устные ответы: совпадений " + matched)
                UiText("Ответ открыт: " + revealed + " · Пропущено: " + skipped)
                UiText("Устные ответы: несовпадений " + counts.oralNonmatch)
                UiText("Распознавание не подтвердило ответ: " + technical)
                UiText("Всего ошибок и неподтверждённых ответов: " + counts.unsuccessful)
            }
            val weak = current.filter { it.outcome == Outcome.INCORRECT || it.outcome == Outcome.REVEALED }
                .mapNotNull { byId[it.wordId] }.distinctBy { it.id }
            if (weak.isNotEmpty()) {
                DesignPanel(accent = MaterialTheme.colorScheme.error, neutral = true) {
                    UiText("Слова для повторения", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Normal)
                    weak.forEach { item -> UiText(item.hebrew + " — " + item.translation) }
                }
            }
            DesignPanel(neutral = true) {
                UiText("Общий прогресс", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Normal)
                UiText("Сохранено ответов за всё время: " + history.size)
                UiText("Слов с оценкой знания: " + history.filter {
                    it.skill == Skill.RECOGNITION &&
                        it.outcome in setOf(Outcome.CORRECT, Outcome.INCORRECT, Outcome.REVEALED)
                }.map { it.wordId }.distinct().size + " из " + entries.size)
                UiText("Распознанные устные ответы учитываются отдельно и не подтверждают качество произношения.",
                    style = MaterialTheme.typography.bodySmall)
            }
            ReferenceButton(onClick = { keys = arrayListOf(); index = 0; session = UUID.randomUUID().toString() },
                modifier = Modifier.fillMaxWidth()) { UiText("Новая проверка") }
            return@Column
        }
        if (entry == null || task == null) { UiText("Слово недоступно"); return@Column }
        val finish: (Outcome) -> Unit = { outcome ->
            if (pending == null) {
                speech.cancel()
                pendingAt = System.currentTimeMillis()
                pending = outcome.name
            }
        }
        AssessmentProgress(index, keys.size)
        DifficultyWheel(shared!!.band, manualRequest == null && difficultyBands.isNotEmpty(),
            onChange = { requested -> if (manualRequest == null) manualRequest = requested }, compact = true)
        if (manualRequest != null) UiText("Сохраняем уровень…", style = MaterialTheme.typography.bodySmall)
        else if (plannedBand != shared!!.band) UiText("Новый уровень применяется со следующего задания.", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(12.dp))
        key(session, index) {
            val question = legacyBank[entry.id]
            if (task.skill == Skill.RECOGNITION && runtime != null) {
                val mode = if (contextPrompt(entry.id)) RootExerciseMode.CONTEXT_RECOGNITION else RootExerciseMode.FORWARD
                val rootQuestion = runtime.bank.choice(entry.id, mode, session.hashCode().toLong() + index)
                if (rootQuestion != null) RootChoiceContent(rootQuestion, finish)
                else UiText("Тип задания недоступен")
            } else if (task.skill == Skill.RECOGNITION && question != null) {
                RecognitionQuestion(entry, question, session.hashCode() + index, finish)
            } else if (task.skill == Skill.RECALL && entry.id in recallIds) {
                RecallQuestion(entry, speech, canRecord, finish = finish)
            } else UiText("Тип задания недоступен")
        }
    }
}

@Composable
internal fun RecognitionQuestion(entry: VocabularyEntry, question: PlacementQuestion, seed: Int, finish: (Outcome) -> Unit) {
    val correct = question.options[question.correct]
    val options = remember(question, seed) { question.options.shuffled(Random(seed)) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    // No illustration, transliteration or other answer clue before selection.
    ReferenceWordPrompt(entry.hebrew, "Выбери перевод")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        options.forEach { option ->
            DesignAnswer(option, option == selected, option == correct, selected != null) {
                if (selected == null) selected = option
            }
        }
    }
    if (selected != null) {
        UiText(if (selected == correct) "Правильно" else "Правильный ответ: " + correct)
        LaunchedEffect(selected) {
            kotlinx.coroutines.delay(2000L)
            finish(if (selected == correct) Outcome.CORRECT else Outcome.INCORRECT)
        }
    } else {
        Spacer(Modifier.height(14.dp))
        AssessmentSkipButton(onClick = { finish(Outcome.SKIPPED) })
    }
}

/** Score the first completed recording once. A decoder failure is not proof of
 * lack of knowledge, but is an unsuccessful answer in the session. */
internal fun recallAttemptOutcome(result: Recognition.Result?, approved: Set<String>): Outcome =
    when {
        result?.let { AnswerAssessment.spokenOutcome(it, approved) } == SpokenOutcome.MATCH -> Outcome.ASR_MATCH
        result?.status == Recognition.Status.TRANSCRIPT && !result.text.isNullOrBlank() -> Outcome.INCORRECT
        else -> Outcome.TECHNICAL_RETRY
    }

@Composable
internal fun RecallAnswerFeedback(entry: VocabularyEntry, outcome: Outcome, speaker: OfflineHebrewSpeaker,
                                  beforeListen: () -> Unit = {}) {
    val matched = outcome == Outcome.ASR_MATCH
    HebrewText(spokenHebrew(entry), Modifier.fillMaxWidth().testTag("recall-correct-word")
        .semantics {
            liveRegion = LiveRegionMode.Polite
            stateDescription = if (matched) "Ответ совпал" else "Ответ не подтверждён"
        }, 30, color = if (matched) Color(0xFF269E58) else MaterialTheme.colorScheme.error)
    if (!matched) {
        PronunciationButton(entry, speaker, label = "Прослушать", tag = "recall-listen", beforePlay = beforeListen)
    }
}

/** The two pre-answer alternatives share alignment, not visual priority. */
@Composable
internal fun RecallActions(onListen: () -> Unit, onSkip: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ReferenceButton(onClick = onListen,
            modifier = Modifier.widthIn(max = 248.dp).fillMaxWidth().testTag("recall-hint")) {
            Icon(painterResource(R.drawable.ic_layered_speaker), null, tint = layerGold,
                modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            UiText("Прослушать ответ")
        }
        ReferenceButton(onClick = onSkip, paperAction = true,
            modifier = Modifier.widthIn(max = 248.dp).fillMaxWidth().testTag("recall-skip")) {
            UiText("Пропустить")
        }
    }
}

@Composable
internal fun RecallQuestion(entry: VocabularyEntry, speech: SpeechAttempt, canRecord: () -> Boolean,
                            hintPlayback: ((String) -> Unit)? = null, finish: (Outcome) -> Unit) {
    var state by remember { mutableStateOf<SpeechAttempt.State?>(null) }
    var firstOutcome by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingPermission by remember { mutableStateOf(false) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var manualStop by rememberSaveable { mutableStateOf(false) }
    var showMeasurements by rememberSaveable { mutableStateOf(false) }
    val speaker = rememberOfflineHebrewSpeaker()
    val context = LocalContext.current
    val approved = remember(entry) { setOfNotNull(entry.hebrew, entry.hebrewWithNiqqud) + entry.validatedSpokenAnswers }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pendingPermission = false; denied = !granted
        if (granted && canRecord() && firstOutcome == null) speech.startAssessment(!manualStop)
    }
    DisposableEffect(speech, entry.id) {
        speech.observe { updated ->
            if (updated.phase == SpeechAttempt.Phase.FINISHED && firstOutcome == null) {
                firstOutcome = recallAttemptOutcome(updated.result, approved).name
            }
            state = updated
        }
        onDispose { speech.detach() }
    }
    val phase = state?.phase ?: SpeechAttempt.Phase.IDLE
    val busy = phase == SpeechAttempt.Phase.LOADING || phase == SpeechAttempt.Phase.RECORDING || phase == SpeechAttempt.Phase.RECOGNIZING
    val outcome = firstOutcome?.let(Outcome::valueOf)
    UiText(stringResource(R.string.assessment_prompt), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Normal)
    ReferenceWordPrompt(entry.translation)
    val message = when (phase) {
        SpeechAttempt.Phase.LOADING -> "Подготовка микрофона"
        SpeechAttempt.Phase.RECORDING -> "Идёт запись"
        SpeechAttempt.Phase.RECOGNIZING -> "Распознаём речь"
        else -> if (denied && outcome == null) "Микрофон недоступен. Можно прослушать ответ." else null
    }
    if (message != null) UiText(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    if (outcome != null) {
        RecallAnswerFeedback(entry, outcome, speaker, beforeListen = speech::stopPlayback)
    }
    if (!busy && outcome == null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = manualStop, onCheckedChange = { manualStop = it }, enabled = !pendingPermission)
            UiText("Останавливать запись вручную")
        }
    }
    when {
        phase == SpeechAttempt.Phase.RECORDING -> ReferenceMic("Остановить запись", recording = true, onClick = speech::stop)
        busy -> CircularProgressIndicator()
        outcome == null ->
            ReferenceMic(label = "Записать ответ", enabled = !pendingPermission, onClick = {
                denied = false
                if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    if (canRecord()) speech.startAssessment(!manualStop)
                } else { pendingPermission = true; permission.launch(Manifest.permission.RECORD_AUDIO) }
            })
    }
    val measurements = state?.measurements.orEmpty()
    if (outcome != null && (measurements.isNotEmpty() || state?.hasRecording == true)) {
        TextButton(onClick = {
            if (showMeasurements) speech.stopPlayback()
            showMeasurements = !showMeasurements
        }) { UiText(if (showMeasurements) "Скрыть диагностику" else "Диагностика записи") }
        if (showMeasurements) {
            if (speaker.state != OfflineHebrewSpeaker.State.SPEAKING &&
                speaker.state != OfflineHebrewSpeaker.State.PREPARING) RecordingPlayback(speech, state)
            if (measurements.isNotEmpty()) UiText(measurements.replace(" | ", "\n"), style = MaterialTheme.typography.bodySmall)
        }
    }
    if (busy) ReferenceButton(onClick = speech::cancel) { UiText("Отменить") }
    else if (!pendingPermission) {
        if (outcome != null) {
            ReferenceButton(onClick = {
                speaker.stop()
                finish(outcome)
            }, modifier = Modifier.fillMaxWidth()) { UiText("Следующее задание") }
        } else {
            RecallActions(onListen = {
                if (firstOutcome == null) {
                    speech.stopPlayback()
                    firstOutcome = Outcome.REVEALED.name
                    val target = spokenHebrew(entry)
                    if (hintPlayback != null) hintPlayback(target) else speaker.speak(target)
                }
            }, onSkip = {
                speaker.stop()
                finish(Outcome.SKIPPED)
            })
        }
    }
}

/** UI counts only; evidence and spaced-review rules are unchanged. */
internal data class AssessmentDisplayCounts(val correctTranslation: Int, val wrongTranslation: Int,
    val oralNonmatch: Int, val unsuccessful: Int)

internal fun assessmentDisplayCounts(current: List<Evidence>) = AssessmentDisplayCounts(
    current.count { it.skill == Skill.RECOGNITION && it.outcome == Outcome.CORRECT },
    current.count { it.skill == Skill.RECOGNITION && it.outcome == Outcome.INCORRECT },
    current.count { it.skill == Skill.RECALL && it.outcome == Outcome.INCORRECT },
    current.count { it.outcome == Outcome.INCORRECT || it.outcome == Outcome.TECHNICAL_RETRY },
)
