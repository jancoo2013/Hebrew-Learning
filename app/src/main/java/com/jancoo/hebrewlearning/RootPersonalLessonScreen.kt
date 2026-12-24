package com.jancoo.hebrewlearning

import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.jancoo.hebrewlearning.adaptive.*
import com.jancoo.hebrewlearning.asr.SpeechAttempt
import com.jancoo.hebrewlearning.data.Catalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.util.UUID

private const val ROOT_QUEUE = "personal_queue_v2"
private const val ROOT_CURSOR = "personal_cursor_v2"
private const val ROOT_SESSION = "personal_session_v2"

@Composable
internal fun RootChoiceContent(question: RootChoiceQuestion, finish: (Outcome) -> Unit) {
    var selected by rememberSaveable(question.id, question.mode.name) { mutableStateOf<String?>(null) }
    val correct = question.options[question.correctIndex]
    val instruction = when (question.mode) {
        RootExerciseMode.CONTEXT_RECOGNITION -> "Выбери значение выделенного слова"
        RootExerciseMode.REVERSE -> "Выбери слово на иврите"
        else -> "Выбери перевод"
    }
    if (question.mode == RootExerciseMode.CONTEXT_RECOGNITION) {
        val start = requireNotNull(question.targetStart)
        val end = start + requireNotNull(question.targetLength)
        val highlight = skyAccent(referenceDark())
        LayeredPanel(Modifier.fillMaxWidth(), blue = true) {
          Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            UiText(instruction, Modifier.fillMaxWidth(), color = Color.White, textAlign = TextAlign.Center)
            UiText(buildAnnotatedString {
                append(question.prompt.substring(0, start))
                withStyle(SpanStyle(color = highlight, fontWeight = FontWeight.Bold)) {
                    append(question.prompt.substring(start, end))
                }
                append(question.prompt.substring(end))
            }, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.headlineSmall.copy(textDirection = TextDirection.Rtl))
          }
        }
    } else ReferenceWordPrompt(question.prompt, instruction)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        question.options.forEach { option ->
            DesignAnswer(option.text, selected == option.id, option.id == correct.id, selected != null) {
                if (selected == null) selected = option.id
            }
        }
    }
    if (selected != null) {
        UiText(if (selected == correct.id) "Правильно" else "Правильный ответ: " + correct.text)
        LaunchedEffect(selected) {
            kotlinx.coroutines.delay(2000L)
            finish(if (selected == correct.id) Outcome.CORRECT else Outcome.INCORRECT)
        }
    } else {
        Spacer(Modifier.height(14.dp))
        AssessmentSkipButton(onClick = { finish(Outcome.SKIPPED) })
    }
}

@Composable
internal fun RootPersonalLessonScreen(catalog: Catalog, runtime: RootRuntime, speech: SpeechAttempt,
                                      canRecord: () -> Boolean, onDone: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val prefs = remember(context) { context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE) }
    val store = remember(context) { ProgressStore(context) }
    val scope = rememberCoroutineScope()
    val byId = remember(catalog) { catalog.entries.associateBy { it.id } }
    val categories = remember(catalog) { catalog.categories.associateBy { it.id } }
    val ids = byId.keys
    var plan by remember { mutableStateOf<RootLessonPlan?>(null) }
    var session by remember { mutableStateOf("") }
    var index by remember { mutableIntStateOf(0) }
    var reviewIndex by remember(session) { mutableIntStateOf(-1) }
    var error by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<List<Evidence>?>(null) }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingAt by rememberSaveable { mutableLongStateOf(0L) }
    var pendingReceipt by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(catalog, retry) {
        if (plan != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val encoded = prefs.getString(ROOT_QUEUE, null)
                if (encoded != null || prefs.contains(ROOT_SESSION) || prefs.contains(ROOT_CURSOR)) {
                    val restored = requireNotNull(RootLessonQueueCodec.decode(requireNotNull(encoded), runtime.curriculum))
                    val id = requireNotNull(prefs.getString(ROOT_SESSION, null))
                    val cursor = prefs.getInt(ROOT_CURSOR, -1)
                    require(id.matches(Regex("[a-fA-F0-9-]{36}")) && cursor in 0..restored.steps.size && restored.steps.isNotEmpty())
                    Triple(restored, id, cursor)
                } else {
                    val history = store.read()
                    val now = System.currentTimeMillis()
                    val band = SharedDifficultyStore(context).load(catalog.difficultyBands, history).band
                    val ready = StoryReadiness.refresh(context, ids, history)
                    val viewed = ids.mapNotNull { id -> prefs.getLong("viewed_" + id, -1).takeIf { it >= 0 }?.let { id to it } }.toMap()
                    val next = RootLessonPlanner.plan(runtime.curriculum, band, history, viewed, now,
                        StoryPolicy.focus(ids, history, ready, now), availableCards = ids.filter(::hasLearningCard).toSet())
                    check(next.steps.isNotEmpty()) { "No eligible lesson steps" }
                    val newId = UUID.randomUUID().toString()
                    check(prefs.edit().putString(ROOT_QUEUE, RootLessonQueueCodec.encode(next))
                        .putString(ROOT_SESSION, newId).putInt(ROOT_CURSOR, 0).commit())
                    Triple(next, newId, 0)
                }
            }
        }
        loaded.onSuccess { (next, id, cursor) -> plan = next; session = id; index = cursor }
            .onFailure { Log.e("RootLesson", "Lesson load failed", it); error = true }
    }

    val current = plan?.steps?.getOrNull(index)
    LaunchedEffect(session, index, pending, retry) {
        val value = pending ?: return@LaunchedEffect
        if (plan == null || session.isEmpty()) return@LaunchedEffect
        if (pendingReceipt != session + "-" + index || current == null) {
            pending = null; pendingReceipt = null
            return@LaunchedEffect
        }
        val step = current ?: return@LaunchedEffect
        busy = true
        val saved = withContext(Dispatchers.IO) {
            runCatching {
                when (step) {
                    is RootLessonStep.Introduction -> {
                        require(value == "INTRO")
                        val editor = prefs.edit()
                        step.targetIds.forEach { id -> editor.putLong("viewed_" + id, pendingAt) }
                        check(editor.putInt(ROOT_CURSOR, index + 1).commit())
                    }
                    is RootLessonStep.Exercise -> {
                        val outcome = Outcome.valueOf(value)
                        val skill = if (step.mode == RootExerciseMode.RECALL) Skill.RECALL else Skill.RECOGNITION
                        val prompt = when (step.mode) {
                            RootExerciseMode.FORWARD -> Prompt.TEXT_CHOICE
                            RootExerciseMode.CONTEXT_RECOGNITION -> Prompt.CONTEXT
                            RootExerciseMode.REVERSE -> Prompt.REVERSE_CHOICE
                            RootExerciseMode.RECALL -> Prompt.RUSSIAN_TO_HEBREW
                        }
                        check(store.appendOnce(session + "-" + index, Evidence(step.wordId, skill, prompt, pendingAt,
                            outcome, when (outcome) { Outcome.REVEALED -> 2; Outcome.HINTED -> 1; else -> 0 })))
                        StoryReadiness.refresh(context, ids, store.read())
                        check(prefs.edit().putInt(ROOT_CURSOR, index + 1).commit())
                    }
                }
            }
        }
        busy = false
        if (saved.isSuccess) { pending = null; pendingReceipt = null; index++ }
        else { Log.e("RootLesson", "Lesson save failed", saved.exceptionOrNull()); error = true }
    }
    LaunchedEffect(session, index, retry) {
        val lesson = plan ?: return@LaunchedEffect
        if (index < lesson.steps.size) return@LaunchedEffect
        val summary = withContext(Dispatchers.IO) {
            runCatching {
                val history = store.read()
                SharedDifficultyStore(context).afterAssessment(catalog.difficultyBands, history)
                StoryReadiness.refresh(context, ids, history)
                store.readSession(session)
            }
        }
        summary.onSuccess { result = it }.onFailure { error = true }
    }

    fun advance(value: String) {
        if (pending == null && !busy) {
            speech.cancel()
            pendingAt = System.currentTimeMillis()
            pendingReceipt = session + "-" + index
            pending = value
        }
    }

    Column(Modifier.fillMaxSize().testTag("personal-lesson-screen").verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (error) {
            UiText("Не удалось открыть или сохранить занятие. История не сброшена.", Modifier.testTag("personal-lesson-error"))
            ReferenceButton(onClick = { error = false; retry++ }, modifier = Modifier.fillMaxWidth()) { UiText("Повторить") }
            return@Column
        }
        val lesson = plan
        if (lesson == null || pending != null || busy) {
            CircularProgressIndicator()
            UiText(if (pending != null) "Сохраняем результат…" else "Подбираем задания…")
            return@Column
        }
        if (index >= lesson.steps.size) {
            UiText("Занятие завершено", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Normal)
            val history = result
            if (history == null) { CircularProgressIndicator(); return@Column }
            DesignPanel {
                UiText("Новых слов: " + lesson.newIds.size)
                UiText("Верных ответов: " + history.count { it.outcome == Outcome.CORRECT })
                UiText("Слова для повторения: " + history.filter { it.outcome in setOf(Outcome.INCORRECT, Outcome.REVEALED, Outcome.HINTED) }.map { it.wordId }.distinct().size)
                UiText("Устные совпадения: " + history.count { it.outcome == Outcome.ASR_MATCH })
            }
            ReferenceButton(enabled = !busy, gold = true, onClick = {
                busy = true
                scope.launch {
                    val cleared = withContext(Dispatchers.IO) {
                        prefs.edit().remove(ROOT_QUEUE).remove(ROOT_SESSION).remove(ROOT_CURSOR).commit()
                    }
                    busy = false
                    if (cleared) onDone() else error = true
                }
            }, modifier = Modifier.fillMaxWidth()) { UiText("Вернуться к обучению") }
            return@Column
        }
        val displayIndex = reviewIndex.takeIf { it in 0 until index && lesson.steps[it] is RootLessonStep.Introduction } ?: index
        val step = lesson.steps.getOrNull(displayIndex) ?: return@Column
        LessonProgress(displayIndex, lesson.steps.size, continuous = true)
        key(session, displayIndex) {
            Column(Modifier.fillMaxWidth().testTag("personal-root-step-" + displayIndex),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (step) {
                is RootLessonStep.Introduction -> {
                    val entry = byId.getValue(step.visibleIds.first())
                    val category = categories.getValue(entry.categoryId)
                    UiText(if (step.targetIds.size == 1) "Новое слово" else "Новые слова", style = MaterialTheme.typography.titleLarge)
                    StudyCardSwipe(
                        onNext = {
                            if (displayIndex < index) reviewIndex = if (displayIndex + 1 < index) displayIndex + 1 else -1
                            else advance("INTRO")
                        },
                        onPrevious = if (lesson.steps.getOrNull(displayIndex - 1) is RootLessonStep.Introduction)
                            ({ reviewIndex = displayIndex - 1 }) else null,
                    ) {
                        if (step.presentationId.startsWith("root-card-")) {
                            LearningWordCard(entry, category, true, step.visibleIds.toSet())
                        } else {
                            WordCard(entry, category, true)
                        }
                    }
                    step.targetIds.mapNotNull { runtime.bank.items[it] }
                        .filter { it.mode == RootExerciseMode.CONTEXT_RECOGNITION }.forEach { item ->
                            DesignPanel {
                                UiText("Пример значения")
                                HebrewText(item.prompt, Modifier.fillMaxWidth(), 22)
                                UiText(item.options.first().text)
                            }
                        }
                }
                is RootLessonStep.Exercise -> {
                    if (step.mode == RootExerciseMode.RECALL) {
                        RecallQuestion(byId.getValue(step.wordId), speech, canRecord) { advance(it.name) }
                    } else {
                        val question = runtime.bank.choice(step.wordId, step.mode, session.hashCode().toLong() + index)
                        if (question != null) RootChoiceContent(question) { advance(it.name) }
                        else UiText("Задание недоступно")
                    }
                }
            }
            }
        }
    }
}
