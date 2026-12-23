package com.jancoo.hebrewlearning

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import com.jancoo.hebrewlearning.adaptive.*
import com.jancoo.hebrewlearning.asr.SpeechAttempt
import com.jancoo.hebrewlearning.data.Catalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.abs

internal const val COURSE_PREF = "learning_course_v1"
internal const val PERSONAL_COURSE = "all"
internal const val WORDS_PER_LESSON = 5

internal data class CourseLesson(val ids: List<String>, val cursor: Int = 0) {
    init { require(ids.size in 1..WORDS_PER_LESSON && ids.distinct() == ids && cursor in 0..ids.size) }
    val finished get() = cursor == ids.size
}

internal data class CourseQuiz(val ids: List<String>, val session: String, val cursor: Int = 0, val correct: Int = 0, val matched: Int = 0) {
    init {
        require(ids.isNotEmpty() && ids.distinct() == ids && cursor in 0..ids.size && correct in 0..cursor && matched in 0..cursor && correct + matched <= cursor)
        require(session.matches(Regex("[a-fA-F0-9-]{36}")))
    }
    val finished get() = cursor == ids.size
}

/** A single learning/checking policy for every level and every category. */
internal data class CourseState(
    val learned: List<String> = emptyList(),
    val pending: List<String> = emptyList(),
    val lessons: Map<String, CourseLesson> = emptyMap(),
    val quiz: CourseQuiz? = null,
) {
    init { require(learned.distinct() == learned && pending.distinct() == pending && learned.containsAll(pending)) }

    fun nextWords(scope: String, orderedEligible: List<String>): List<String> {
        val reserved = lessons.filter { (key, lesson) -> key != scope && !lesson.finished }
            .values.flatMap { it.ids }.toSet()
        return orderedEligible.distinct().filter { it !in learned && it !in reserved }.take(WORDS_PER_LESSON)
    }

    fun startLesson(scope: String, orderedEligible: List<String>): CourseState {
        if (lessons[scope]?.finished == false) return this
        val ids = nextWords(scope, orderedEligible)
        return if (ids.isEmpty()) this else copy(lessons = lessons + (scope to CourseLesson(ids)))
    }

    fun move(scope: String, delta: Int): CourseState {
        require(delta == -1 || delta == 1)
        val lesson = lessons[scope] ?: return this
        if (lesson.finished) return this
        val next = lesson.copy(cursor = (lesson.cursor + delta).coerceIn(0, lesson.ids.size))
        // Only a completed lesson contributes to the cumulative optional quiz.
        val newWords = if (next.finished) lesson.ids.filter { it !in learned } else emptyList()
        return copy(learned = learned + newWords, pending = pending + newWords,
            lessons = lessons + (scope to next))
    }

    fun beginQuiz(eligible: Set<String>, session: String): CourseState {
        if (quiz?.finished == false) return this
        val ids = (if (pending.isNotEmpty()) pending else learned).filter { it in eligible }
        return if (ids.isEmpty()) this else copy(quiz = CourseQuiz(ids, session))
    }

    fun answer(isCorrect: Boolean, asrMatch: Boolean = false): CourseState {
        val current = requireNotNull(quiz)
        if (current.finished) return this
        val updated = current.copy(cursor = current.cursor + 1, correct = current.correct + if (isCorrect) 1 else 0,
            matched = current.matched + if (asrMatch) 1 else 0)
        return copy(quiz = updated,
            pending = if (updated.finished) pending.filterNot { it in updated.ids } else pending)
    }
}

internal object CourseCodec {
    private fun list(objectValue: JSONObject, key: String): List<String> =
        objectValue.getJSONArray(key).let { array -> List(array.length()) { array.getString(it) } }

    fun encode(state: CourseState): String = JSONObject().apply {
        put("learned", JSONArray(state.learned))
        put("pending", JSONArray(state.pending))
        put("lessons", JSONObject().apply {
            state.lessons.forEach { (scope, lesson) ->
                put(scope, JSONObject().put("ids", JSONArray(lesson.ids)).put("cursor", lesson.cursor))
            }
        })
        put("quiz", state.quiz?.let {
            JSONObject().put("ids", JSONArray(it.ids)).put("session", it.session)
                .put("cursor", it.cursor).put("correct", it.correct).put("matched", it.matched)
        } ?: JSONObject.NULL)
    }.toString()

    fun decode(encoded: String): CourseState = JSONObject(encoded).let { obj ->
        val lessons = obj.getJSONObject("lessons")
        CourseState(list(obj, "learned"), list(obj, "pending"),
            lessons.keys().asSequence().associateWith { key ->
                lessons.getJSONObject(key).let { CourseLesson(list(it, "ids"), it.getInt("cursor")) }
            },
            obj.optJSONObject("quiz")?.let {
                CourseQuiz(list(it, "ids"), it.getString("session"), it.getInt("cursor"), it.getInt("correct"), it.optInt("matched", 0))
            })
    }
}

private class CourseWords(private val catalog: Catalog) {
    val byId = catalog.entries.associateBy { it.id }
    val categories = catalog.categories.associateBy { it.id }
    val runtime = catalog.rootRuntime
    val legacyBank = RecognitionBank.questions(catalog.entries)
    private val recallIds = runtime?.let { root -> root.curriculum.eligibleIds.filter { root.curriculum.supports(it, RootExerciseMode.RECALL) }.toSet() }
        ?: SpokenPromptEligibility.ids(catalog.entries)
    fun canRecall(id: String) = id in recallIds
    val eligible: Set<String> = catalog.entries.filter {
        hasLearningCard(it.id) && (runtime?.curriculum?.eligibleIds?.contains(it.id) ?: legacyBank.containsKey(it.id))
    }.map { it.id }.toSet()

    fun ordered(scope: String, band: Int): List<String> = catalog.entries
        .filter { it.id in eligible && (scope == PERSONAL_COURSE || it.categoryId == scope) }
        .sortedWith(compareBy({ abs((catalog.difficultyBands[it.id] ?: 1) - band) },
            { catalog.difficultyBands[it.id] ?: 1 }))
        .map { it.id }
}

private class CoursePreferences(private val prefs: SharedPreferences, private val eligible: Set<String>) {
    fun load(): CourseState {
        val saved = prefs.getString(COURSE_PREF, null)
        if (saved != null) return CourseCodec.decode(saved)
        // Preserve old exposures and the entire evidence database; do not resume an old forced quiz.
        val viewed = eligible.filter { prefs.getLong("viewed_" + it, -1L) >= 0 }
        return CourseState(learned = viewed)
    }

    fun save(state: CourseState, viewed: String? = null): Boolean {
        val editor = prefs.edit().putString(COURSE_PREF, CourseCodec.encode(state))
        if (viewed != null && !prefs.contains("viewed_" + viewed))
            editor.putLong("viewed_" + viewed, System.currentTimeMillis())
        return editor.commit()
    }
}

@Composable
internal fun CourseStudyScreen(
    catalog: Catalog,
    scope: String,
    speech: SpeechAttempt,
    canRecord: () -> Boolean,
    onCheck: () -> Unit,
    onDone: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val speaker = rememberOfflineHebrewSpeaker()
    val prefs = remember(context) { context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE) }
    val words = remember(catalog) { CourseWords(catalog) }
    val storage = remember(prefs, words) { CoursePreferences(prefs, words.eligible) }
    var state by remember(scope) { mutableStateOf<CourseState?>(null) }
    var error by remember(scope) { mutableStateOf(false) }
    var retry by remember(scope) { mutableIntStateOf(0) }
    val band = prefs.getInt("difficulty_current", prefs.getInt("placement_band", 1)).coerceIn(1, 6)
    val ordered = remember(words, scope, band) { words.ordered(scope, band) }
    LaunchedEffect(scope, retry) {
        runCatching {
            val saved = storage.load()
            val next = if (saved.lessons[scope] == null) saved.startLesson(scope, ordered) else saved
            if (next != saved) check(storage.save(next))
            next
        }.onSuccess { state = it }.onFailure { error = true }
    }
    Column(Modifier.fillMaxSize().testTag("course-study-screen").verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (error) {
            Text("Не удалось сохранить или открыть урок. Учебная история не сброшена.")
            ReferenceButton(onClick = { error = false; retry++ }, modifier = Modifier.fillMaxWidth()) { Text("Повторить") }
            return@Column
        }
        val current = state
        if (current == null) { CircularProgressIndicator(); return@Column }
        val lesson = current.lessons[scope]
        if (lesson == null || lesson.finished) {
            Text(if (lesson?.finished == true) "Урок завершён" else "Новых слов больше нет",
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (lesson?.finished == true) Text("Изучено слов: " + lesson.ids.size)
            Text("Слов для проверки: " + current.pending.size)
            if (current.pending.isNotEmpty() || current.learned.isNotEmpty()) {
                ReferenceButton(onClick = { speech.cancel(); onCheck() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Проверка знаний")
                }
            }
            if (current.nextWords(scope, ordered).isNotEmpty()) {
                ReferenceButton(onClick = {
                    val next = current.startLesson(scope, ordered)
                    if (storage.save(next)) state = next else error = true
                }, modifier = Modifier.fillMaxWidth(), gold = true) { Text("Следующий урок") }
            } else Text("Нет новых доступных карточек.")
            TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Вернуться к обучению") }
            return@Column
        }
        val entry = words.byId[lesson.ids[lesson.cursor]]
        if (entry == null) { Text("Карточка из сохранённого урока недоступна."); return@Column }
        LessonProgress(lesson.cursor, lesson.ids.size, continuous = true)
        Text("Новое слово", style = MaterialTheme.typography.titleLarge)
        fun move(delta: Int) {
            if (state != current || error) return
            val next = current.move(scope, delta)
            if (next == current) return
            speech.cancel()
            speaker.stop()
            if (storage.save(next, if (delta == 1) entry.id else null)) state = next else error = true
        }
        StudyCardSwipe(onNext = { move(1) }, onPrevious = if (lesson.cursor > 0) ({ move(-1) }) else null) {
            key(entry.id) {
                // Only the current word counts. Show unstudied relatives first as memory context.
                LearningWordCard(entry, words.categories.getValue(entry.categoryId), true,
                    studyContext = (current.learned + lesson.ids.take(lesson.cursor)).toSet())
            }
        }
        PronunciationButton(entry, speaker)
    }
}

@Composable
internal fun CourseAssessmentScreen(catalog: Catalog, speech: SpeechAttempt, canRecord: () -> Boolean, onLearn: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val prefs = remember(context) { context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE) }
    val words = remember(catalog) { CourseWords(catalog) }
    val storage = remember(prefs, words) { CoursePreferences(prefs, words.eligible) }
    val progress = remember(context) { ProgressStore(context) }
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<CourseState?>(null) }
    var error by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    val difficultyStore = remember(context) { SharedDifficultyStore(context) }
    var band by remember { mutableIntStateOf(prefs.getInt("difficulty_current", prefs.getInt("placement_band", 1)).coerceIn(1, 6)) }
    var bandBusy by remember { mutableStateOf(false) }
    LaunchedEffect(retry) {
        runCatching {
            val original = storage.load()
            var next = original
            val quiz = original.quiz
            // Recover a receipt committed just before a process death or failed preferences write.
            if (quiz != null && !quiz.finished) {
                val receipts = withContext(Dispatchers.IO) { progress.readSession(quiz.session) }
                require(receipts.size in quiz.cursor..quiz.ids.size && receipts.map { it.wordId } == quiz.ids.take(receipts.size))
                receipts.drop(quiz.cursor).forEach { next = next.answer(it.outcome == Outcome.CORRECT, it.outcome == Outcome.ASR_MATCH) }
            }
            if (next.quiz == null || (next.quiz?.finished == true && next.pending.isNotEmpty())) {
                next = next.beginQuiz(words.eligible, UUID.randomUUID().toString())
            }
            if (next != original) check(storage.save(next))
            next
        }.onSuccess { state = it }.onFailure { error = true }
    }
    Column(Modifier.fillMaxSize().testTag("course-check-screen").verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (error) {
            Text("Не удалось сохранить проверку. Ответы и история не удалены.")
            ReferenceButton(onClick = { error = false; retry++ }, modifier = Modifier.fillMaxWidth()) { Text("Повторить") }
            return@Column
        }
        val current = state
        if (current == null || busy) { CircularProgressIndicator(); return@Column }
        val quiz = current.quiz
        if (quiz == null) {
            Text("Сначала изучи новые слова", style = MaterialTheme.typography.headlineSmall)
            ReferenceButton(onClick = onLearn, modifier = Modifier.fillMaxWidth(), gold = true) { Text("Начать обучение") }
            return@Column
        }
        if (quiz.finished) {
            Text("Проверка завершена", style = MaterialTheme.typography.headlineSmall)
            Text("Верных переводов: " + quiz.correct)
            Text("Устных совпадений: " + quiz.matched)
            val sessionResults by produceState<List<Evidence>?>(null, quiz.session) {
                value = withContext(Dispatchers.IO) { runCatching { progress.readSession(quiz.session) }.getOrNull() }
            }
            sessionResults?.let { results ->
                val errors = results.count { it.outcome == Outcome.INCORRECT || it.outcome == Outcome.TECHNICAL_RETRY }
                Text("Ошибок и неподтверждённых ответов: " + errors)
                Text("Ответ открыт: " + results.count { it.outcome == Outcome.REVEALED } +
                    " · Пропущено: " + results.count { it.outcome == Outcome.SKIPPED })
            }
            Text("Проверено слов: " + quiz.ids.size)
            ReferenceButton(onClick = {
                if (storage.save(current.copy(quiz = null))) onLearn() else error = true
            }, modifier = Modifier.fillMaxWidth(), gold = true) { Text("Вернуться к обучению") }
            return@Column
        }
        val id = quiz.ids[quiz.cursor]
        val entry = words.byId[id]
        val runtime = words.runtime
        val mode = runtime?.curriculum?.primaryMode(id)
        if (entry == null || id !in words.eligible) {
            Text("Сохранённое слово больше недоступно для проверки.")
            return@Column
        }
        val oral = quiz.cursor % 2 == 1 && words.canRecall(id)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                LessonProgress(quiz.cursor, quiz.ids.size, label = "Вопрос", continuous = true)
                Text("Сложность для следующего урока: " + band + " из 6", style = MaterialTheme.typography.bodySmall)
            }
            DifficultyWheel(band, !bandBusy, onChange = { requested ->
                if (!bandBusy) {
                    bandBusy = true
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { runCatching { difficultyStore.manual(catalog.difficultyBands, requested) } }
                        result.onSuccess { band = it.band }.onFailure { error = true }
                        bandBusy = false
                    }
                }
            }, compact = true)
        }
        fun finish(outcome: Outcome) {
            if (busy || state != current) return
            speech.cancel()
            busy = true
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        val prompt = if (oral) Prompt.RUSSIAN_TO_HEBREW else if (mode == RootExerciseMode.CONTEXT_RECOGNITION) Prompt.CONTEXT else Prompt.TEXT_CHOICE
                        check(progress.appendOnce(quiz.session + "-" + quiz.cursor,
                            Evidence(id, if (oral) Skill.RECALL else Skill.RECOGNITION, prompt, System.currentTimeMillis(), outcome,
                                if (outcome == Outcome.REVEALED) 2 else 0)))
                        val committed = progress.readSession(quiz.session)
                        require(committed.size == quiz.cursor + 1 && committed.last().wordId == id)
                        val next = current.answer(committed.last().outcome == Outcome.CORRECT, committed.last().outcome == Outcome.ASR_MATCH)
                        check(storage.save(next))
                        if (next.quiz?.finished == true) {
                            val history = progress.read()
                            runCatching {
                                SharedDifficultyStore(context).afterAssessment(catalog.difficultyBands, history)
                                StoryReadiness.refresh(context, words.byId.keys, history)
                            }
                        }
                        next
                    }
                }
                busy = false
                saved.onSuccess { state = it }.onFailure { error = true }
            }
        }
        key(quiz.session, quiz.cursor) {
            if (oral) RecallQuestion(entry, speech, canRecord) { finish(it) }
            else if (runtime != null && mode != null) {
                val question = runtime.bank.choice(id, mode, quiz.session.hashCode().toLong() + quiz.cursor)
                if (question != null) RootChoiceContent(question) { finish(it) }
                else Text("Задание недоступно: " + entry.hebrew)
            } else {
                val question = words.legacyBank[id]
                if (question != null) RecognitionQuestion(entry, question, quiz.session.hashCode() + quiz.cursor) { finish(it) }
                else Text("Задание недоступно: " + entry.hebrew)
            }
        }
    }
}
