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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jancoo.hebrewlearning.adaptive.*
import com.jancoo.hebrewlearning.asr.SpeechAttempt
import com.jancoo.hebrewlearning.data.Catalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.random.Random

private const val QUEUE = "personal_queue_v1"
private const val CURSOR = "personal_cursor_v1"
private const val SESSION = "personal_session_v1"

/** A guided session across the entire catalog. The queue and cursor survive leaving the screen. */
@Composable
internal fun PersonalLessonScreen(catalog: Catalog, speech: SpeechAttempt, canRecord: () -> Boolean, onDone: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE) }
    val legacy = remember { prefs.contains(QUEUE) }
    val runtime = catalog.rootRuntime
    if (runtime == null || legacy) LegacyPersonalLessonScreen(catalog, speech, canRecord, onDone)
    else RootPersonalLessonScreen(catalog, runtime, speech, canRecord, onDone)
}

@Composable
private fun LegacyPersonalLessonScreen(catalog: Catalog, speech: SpeechAttempt, canRecord: () -> Boolean, onDone: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val prefs = remember(context) { context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE) }
    val store = remember(context) { ProgressStore(context) }
    val scope = rememberCoroutineScope()
    val bank = remember(catalog) { RecognitionBank.questions(catalog.entries) }
    val reverse = remember(catalog) { RecognitionBank.reverseQuestions(catalog.entries) }
    val recall = remember(catalog) { SpokenPromptEligibility.ids(catalog.entries) }
    val byId = remember(catalog) { catalog.entries.associateBy { it.id } }
    val ids = byId.keys
    var steps by remember { mutableStateOf<List<LessonStep>>(emptyList()) }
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
        if (steps.isNotEmpty()) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val existing = prefs.getString(QUEUE, null)?.split(',')?.map { LessonStep.fromKey(it) }
                val existingSession = prefs.getString(SESSION, null)
                val cursor = prefs.getInt(CURSOR, 0)
                val valid = existing != null && existing.isNotEmpty() && existingSession != null &&
                    existingSession.matches(Regex("[a-fA-F0-9-]{36}")) && cursor in 0..existing.size &&
                    existing.all { step -> step.wordId in ids && when (step.mode) {
                        LessonMode.INTRO, LessonMode.FORWARD -> step.wordId in bank
                        LessonMode.REVERSE -> step.wordId in reverse
                        LessonMode.RECALL -> step.wordId in recall
                    } }
                if (valid) Triple(requireNotNull(existing), requireNotNull(existingSession), cursor)
                else {
                    val history = store.read()
                    val now = System.currentTimeMillis()
                    val band = SharedDifficultyStore(context).load(catalog.difficultyBands, history).band
                    val ready = StoryReadiness.refresh(context, ids, history)
                    val viewed = ids.filter { prefs.contains("viewed_" + it) }.toSet()
                    val plan = PersonalLessonPlanner.plan(catalog.entries.map { it.id }, bank.keys,
                        reverse.keys, recall, history, viewed, now,
                        catalog.difficultyBands.takeIf { it.keys == ids }?.let { NewWordDifficulty(it, band, band) },
                        StoryPolicy.focus(ids, history, ready, now))
                    check(plan.isNotEmpty()) { "No eligible lesson steps" }
                    val newSession = UUID.randomUUID().toString()
                    check(prefs.edit().putString(QUEUE, plan.joinToString(",") { it.key })
                        .putString(SESSION, newSession).putInt(CURSOR, 0).commit())
                    Triple(plan, newSession, 0)
                }
            }
        }
        loaded.onSuccess { (plan, id, position) -> steps = plan; session = id; index = position }
            .onFailure { Log.e("PersonalLesson", "Lesson load or summary failed", it); error = true }
    }

    val current = steps.getOrNull(index)
    LaunchedEffect(session, index, pending, retry) {
        val step = current ?: return@LaunchedEffect
        val outcome = pending ?: return@LaunchedEffect
        if (pendingReceipt != session + "-" + index) {
            pending = null; pendingReceipt = null
            return@LaunchedEffect
        }
        busy = true
        val saved = withContext(Dispatchers.IO) {
            runCatching {
                if (step.mode == LessonMode.INTRO) {
                    check(prefs.edit().putLong("viewed_" + step.wordId, pendingAt).putInt(CURSOR, index + 1).commit())
                } else {
                    val skill = if (step.mode == LessonMode.RECALL) Skill.RECALL else Skill.RECOGNITION
                    val prompt = when (step.mode) {
                        LessonMode.FORWARD -> Prompt.TEXT_CHOICE
                        LessonMode.REVERSE -> Prompt.REVERSE_CHOICE
                        LessonMode.RECALL -> Prompt.RUSSIAN_TO_HEBREW
                        LessonMode.INTRO -> kotlin.error("Introduction is not evidence")
                    }
                    val value = Outcome.valueOf(outcome)
                    val event = Evidence(step.wordId, skill, prompt, pendingAt, value,
                        when (value) { Outcome.REVEALED -> 2; Outcome.HINTED -> 1; else -> 0 })
                    check(store.appendOnce(session + "-" + index, event))
                    StoryReadiness.refresh(context, ids, store.read())
                    check(prefs.edit().putInt(CURSOR, index + 1).commit())
                }
            }
        }
        busy = false
        if (saved.isSuccess) { pending = null; pendingReceipt = null; index++ }
        else { Log.e("PersonalLesson", "Lesson step save failed", saved.exceptionOrNull()); error = true }
    }
    LaunchedEffect(session, index, retry) {
        if (steps.isEmpty() || index < steps.size) return@LaunchedEffect
        val summary = withContext(Dispatchers.IO) {
            runCatching {
                val history = store.read()
                SharedDifficultyStore(context).afterAssessment(catalog.difficultyBands, history)
                StoryReadiness.refresh(context, ids, history)
                store.readSession(session)
            }
        }
        summary.onSuccess { result = it }.onFailure { Log.e("PersonalLesson", "Lesson load or summary failed", it); error = true }
    }

    fun advance(outcome: String) {
        if (pending == null && !busy) {
            speech.cancel()
            pendingAt = System.currentTimeMillis()
            pendingReceipt = session + "-" + index
            pending = outcome
        }
    }

    Column(Modifier.fillMaxSize().testTag("personal-lesson-screen").verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (error) {
            UiText("Не удалось сохранить занятие. Учебная история сохранена.", Modifier.testTag("personal-lesson-error"))
            ReferenceButton(onClick = { error = false; retry++ }, modifier = Modifier.fillMaxWidth()) { UiText("Повторить") }
            return@Column
        }
        if (steps.isEmpty() || pending != null || busy) {
            CircularProgressIndicator()
            UiText(if (pending != null) "Сохраняем результат…" else "Подбираем задания…")
            return@Column
        }
        if (index >= steps.size) {
            UiText("Занятие завершено", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Normal)
            val history = result
            if (history == null) { CircularProgressIndicator(); return@Column }
            DesignPanel {
                UiText("Новых слов: " + steps.count { it.mode == LessonMode.INTRO })
                UiText("Верных ответов: " + history.count { it.outcome == Outcome.CORRECT })
                UiText("Слова для повторения: " + history.filter { it.outcome in setOf(Outcome.INCORRECT, Outcome.REVEALED) }.map { it.wordId }.distinct().size)
                UiText("Устные совпадения: " + history.count { it.outcome == Outcome.ASR_MATCH })
            }
            ReferenceButton(enabled = !busy, gold = true, onClick = {
                busy = true
                scope.launch {
                    val cleared = withContext(Dispatchers.IO) {
                        prefs.edit().remove(QUEUE).remove(SESSION).remove(CURSOR).commit()
                    }
                    busy = false
                    if (cleared) onDone() else error = true
                }
            }, modifier = Modifier.fillMaxWidth()) { UiText("Вернуться к обучению") }
            return@Column
        }
        val displayIndex = reviewIndex.takeIf { it in 0 until index && steps[it].mode == LessonMode.INTRO } ?: index
        val step = steps.getOrNull(displayIndex) ?: return@Column
        val entry = byId.getValue(step.wordId)
        LessonProgress(displayIndex, steps.size, continuous = true)
        key(session, displayIndex) {
            Column(Modifier.fillMaxWidth().testTag("personal-step-" + step.key), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (step.mode) {
                LessonMode.INTRO -> {
                    UiText("Новое слово", style = MaterialTheme.typography.titleLarge)
                    StudyCardSwipe(
                        onNext = {
                            if (displayIndex < index) reviewIndex = if (displayIndex + 1 < index) displayIndex + 1 else -1
                            else advance("INTRO")
                        },
                        onPrevious = if (steps.getOrNull(displayIndex - 1)?.mode == LessonMode.INTRO)
                            ({ reviewIndex = displayIndex - 1 }) else null,
                    ) {
                        LearningWordCard(entry, catalog.categories.first { it.id == entry.categoryId }, true)
                    }
                }
                LessonMode.FORWARD -> RecognitionQuestion(entry, bank.getValue(entry.id), session.hashCode() + index) { advance(it.name) }
                LessonMode.REVERSE -> {
                    val question = reverse.getValue(entry.id)
                    val correct = question.options[question.correct]
                    val options = remember(question, session, index) { question.options.shuffled(Random(session.hashCode() + index)) }
                    var selected by rememberSaveable { mutableStateOf<String?>(null) }
                    UiText("Выбери слово на иврите", style = MaterialTheme.typography.titleMedium)
                    ReferenceWordPrompt(entry.translation)
                    options.forEach { option ->
                        DesignAnswer(option, option == selected, option == correct, selected != null) {
                            if (selected == null) selected = option
                        }
                    }
                    if (selected != null) {
                        UiText(if (selected == correct) "Правильно" else "Правильный ответ: " + correct)
                        LaunchedEffect(selected) {
                            kotlinx.coroutines.delay(2000L)
                            advance(if (selected == correct) Outcome.CORRECT.name else Outcome.INCORRECT.name)
                        }
                    } else AssessmentSkipButton(onClick = { advance(Outcome.SKIPPED.name) })
                }
                LessonMode.RECALL -> RecallQuestion(entry, speech, canRecord) { advance(it.name) }
            }
            }
        }
    }
}
