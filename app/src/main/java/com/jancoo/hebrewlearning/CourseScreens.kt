package com.jancoo.hebrewlearning

import android.content.Context
import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import androidx.compose.runtime.saveable.rememberSaveable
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

/** Three course sections, independent from the existing six fine-grained difficulty bands. */
internal fun courseLevelForBand(band: Int): Int = (band.coerceIn(1, 6) + 1) / 2
/** Manual changes move between visible groups, while preserving the saved fine band until changed.
 * Enter the nearest internal band of the requested group. */
internal fun courseBandForLevelChange(band: Int, level: Int): Int {
    val old = band.coerceIn(1, 6)
    val target = level.coerceIn(1, 3)
    val current = courseLevelForBand(old)
    return when {
        target > current -> target * 2 - 1
        target < current -> target * 2
        else -> old
    }
}
internal fun courseLevelScope(level: Int): String = "level:" + level.coerceIn(1, 3)
internal fun courseScopeLevel(scope: String): Int? =
    scope.takeIf { it.startsWith("level:") }?.substringAfter(':')?.toIntOrNull()?.takeIf { it in 1..3 }

internal fun lessonMapLevel(scope: String, ids: List<String>, bands: Map<String, Int>): Int =
    courseScopeLevel(scope) ?: courseLevelForBand(ids.firstOrNull()?.let { bands[it] } ?: 1)

internal data class MapLesson(val group: CourseReviewGroup, val level: Int)
internal fun completedMapLessons(state: CourseState, bands: Map<String, Int>): List<MapLesson> =
    state.archivedLessons().mapIndexed { index, item ->
        MapLesson(CourseReviewGroup("Урок " + (index + 1).toString().padStart(2, '0'), item.ids),
            lessonMapLevel(item.scope, item.ids, bands))
    }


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

/** The exact completed lessons are retained independently of the active cursor. */
internal data class CompletedCourseLesson(val scope: String, val ids: List<String>) {
    init { require(scope.isNotBlank() && ids.size in 1..WORDS_PER_LESSON && ids.distinct() == ids) }
}

internal data class CourseReviewGroup(val title: String, val ids: List<String>)

/** A single learning/checking policy for every level and every category. */
internal data class CourseState(
    val learned: List<String> = emptyList(),
    val pending: List<String> = emptyList(),
    val lessons: Map<String, CourseLesson> = emptyMap(),
    val quiz: CourseQuiz? = null,
    val completedLessons: List<CompletedCourseLesson> = emptyList(),
) {
    init { require(learned.distinct() == learned && pending.distinct() == pending && learned.containsAll(pending)) }

    // Older installations stored only the latest lesson per scope. Preserve its actual
    // completed IDs; never pretend to know the grouping of older individual exposures.
    fun archivedLessons(): List<CompletedCourseLesson> =
        (completedLessons + lessons.mapNotNull { (scope, lesson) ->
            if (lesson.finished) CompletedCourseLesson(scope, lesson.ids) else null
        }).distinctBy { it.scope to it.ids }

    fun reviewGroups(scope: String, categoryOf: (String) -> String?): List<CourseReviewGroup> {
        val saved = archivedLessons().filter { scope == PERSONAL_COURSE || it.scope == scope }
        val groups = saved.mapIndexed { index, lesson -> CourseReviewGroup("Урок " + (index + 1), lesson.ids) }
        val covered = saved.flatMap { it.ids }.toSet()
        val old = learned.filter { it !in covered && (scope == PERSONAL_COURSE || categoryOf(it) == scope) }
        return if (old.isEmpty()) groups else groups + CourseReviewGroup("Ранее изученные слова", old)
    }

    fun nextWords(scope: String, orderedEligible: List<String>): List<String> {
        val reserved = lessons.filter { (key, lesson) -> key != scope && !lesson.finished }
            .values.flatMap { it.ids }.toSet()
        return orderedEligible.distinct().filter { it !in learned && it !in reserved }.take(WORDS_PER_LESSON)
    }

    fun startLesson(scope: String, orderedEligible: List<String>): CourseState {
        if (lessons[scope]?.finished == false) return this
        val ids = nextWords(scope, orderedEligible)
        return if (ids.isEmpty()) this else copy(lessons = lessons + (scope to CourseLesson(ids)),
            completedLessons = archivedLessons())
    }

    fun move(scope: String, delta: Int): CourseState {
        require(delta == -1 || delta == 1)
        val lesson = lessons[scope] ?: return this
        if (lesson.finished) return this
        val next = lesson.copy(cursor = (lesson.cursor + delta).coerceIn(0, lesson.ids.size))
        // Only a completed lesson contributes to the cumulative optional quiz.
        val newWords = if (next.finished) lesson.ids.filter { it !in learned } else emptyList()
        return copy(learned = learned + newWords, pending = pending + newWords,
            lessons = lessons + (scope to next),
            completedLessons = if (next.finished) (archivedLessons() + CompletedCourseLesson(scope, lesson.ids))
                .distinctBy { it.scope to it.ids } else completedLessons)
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
        put("completedLessons", JSONArray().apply {
            state.completedLessons.forEach { lesson ->
                put(JSONObject().put("scope", lesson.scope).put("ids", JSONArray(lesson.ids)))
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
            },
            obj.optJSONArray("completedLessons")?.let { records ->
                List(records.length()) { index -> records.getJSONObject(index).let {
                    CompletedCourseLesson(it.getString("scope"), list(it, "ids"))
                } }
            }.orEmpty())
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
        .filter {
            it.id in eligible && when (val level = courseScopeLevel(scope)) {
                null -> scope == PERSONAL_COURSE || it.categoryId == scope
                else -> courseLevelForBand(catalog.difficultyBands[it.id] ?: 1) == level
            }
        }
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
    var reviewOpen by rememberSaveable(scope) { mutableStateOf(false) }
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
    val reviewState = state
    if (reviewOpen && reviewState != null) {
        CourseReviewScreen(catalog, reviewState, scope, speech, onClose = { reviewOpen = false })
        return
    }
    Column(Modifier.fillMaxSize().testTag("course-study-screen").verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (error) {
            UiText("Не удалось сохранить или открыть урок. Учебная история не сброшена.")
            ReferenceButton(onClick = { error = false; retry++ }, modifier = Modifier.fillMaxWidth()) { UiText("Повторить") }
            return@Column
        }
        val current = state
        if (current == null) { CircularProgressIndicator(); return@Column }
        val lesson = current.lessons[scope]
        if (lesson == null || lesson.finished) {
            UiText(if (lesson?.finished == true) "Урок завершён" else "Новых слов больше нет",
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Normal)
            if (lesson?.finished == true) UiText("Изучено слов: " + lesson.ids.size)
            UiText("Слов для проверки: " + current.pending.size)
            if (current.reviewGroups(scope) { words.byId[it]?.categoryId }.isNotEmpty()) {
                ReferenceButton(onClick = { reviewOpen = true }, modifier = Modifier.fillMaxWidth()) {
                    UiText("Пройденные уроки")
                }
            }
            if (current.pending.isNotEmpty() || current.learned.isNotEmpty()) {
                ReferenceButton(onClick = { speech.cancel(); onCheck() }, modifier = Modifier.fillMaxWidth()) {
                    UiText("Проверка знаний")
                }
            }
            if (current.nextWords(scope, ordered).isNotEmpty()) {
                ReferenceButton(onClick = {
                    val next = current.startLesson(scope, ordered)
                    if (storage.save(next)) state = next else error = true
                }, modifier = Modifier.fillMaxWidth(), gold = true) { UiText("Следующий урок") }
            } else UiText("Нет новых доступных карточек.")
            TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { UiText("Вернуться к обучению") }
            return@Column
        }
        val entry = words.byId[lesson.ids[lesson.cursor]]
        if (entry == null) { UiText("Карточка из сохранённого урока недоступна."); return@Column }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { LessonProgress(lesson.cursor, lesson.ids.size, continuous = true) }
            if (current.reviewGroups(scope) { words.byId[it]?.categoryId }.isNotEmpty())
                TextButton(onClick = { speaker.stop(); reviewOpen = true }) { UiText("Пройденные уроки") }
        }
        UiText("Новое слово", style = MaterialTheme.typography.titleLarge)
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
    var reviewMode by rememberSaveable { mutableStateOf("") }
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
    val completedQuiz = state?.quiz?.takeIf { it.finished }
    val sessionResults by produceState<List<Evidence>?>(null, completedQuiz?.session) {
        value = completedQuiz?.let { q -> withContext(Dispatchers.IO) {
            runCatching { progress.readSession(q.session) }.getOrNull()
        } }
    }
    val mistakes = sessionResults?.let(::reviewMistakeIds).orEmpty()
    val reviewState = state
    if (reviewMode.isNotEmpty() && reviewState != null) {
        CourseReviewScreen(catalog, reviewState, PERSONAL_COURSE, speech, mistakes = mistakes,
            autoOpenMistakes = reviewMode == "mistakes", closeLabel = "Назад к проверке", onClose = { reviewMode = "" })
        return
    }
    Column(Modifier.fillMaxSize().testTag("course-check-screen").verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (error) {
            UiText("Не удалось сохранить проверку. Ответы и история не удалены.")
            ReferenceButton(onClick = { error = false; retry++ }, modifier = Modifier.fillMaxWidth()) { UiText("Повторить") }
            return@Column
        }
        val current = state
        if (current == null || busy) { CircularProgressIndicator(); return@Column }
        val quiz = current.quiz
        if (quiz == null) {
            UiText("Сначала изучи новые слова", style = MaterialTheme.typography.headlineSmall)
            ReferenceButton(onClick = onLearn, modifier = Modifier.fillMaxWidth(), gold = true) { UiText("Начать обучение") }
            return@Column
        }
        if (quiz.finished) {
            UiText("Проверка завершена", style = MaterialTheme.typography.headlineSmall)
            UiText("Верных переводов: " + quiz.correct)
            UiText("Устных совпадений: " + quiz.matched)
            sessionResults?.let { results ->
                val errors = results.count { it.outcome == Outcome.INCORRECT || it.outcome == Outcome.TECHNICAL_RETRY }
                UiText("Ошибок и неподтверждённых ответов: " + errors)
                UiText("Ответ открыт: " + results.count { it.outcome == Outcome.REVEALED } +
                    " · Пропущено: " + results.count { it.outcome == Outcome.SKIPPED })
            }
            UiText("Проверено слов: " + quiz.ids.size)
            if (mistakes.isNotEmpty()) {
                ReferenceButton(onClick = { reviewMode = "mistakes" }, modifier = Modifier.fillMaxWidth()) {
                    UiText("Повторить ошибки и пропуски")
                }
            }
            if (current.learned.isNotEmpty()) {
                ReferenceButton(onClick = { reviewMode = "history" }, modifier = Modifier.fillMaxWidth()) {
                    UiText("Пройденные уроки")
                }
            }
            ReferenceButton(onClick = {
                if (storage.save(current.copy(quiz = null))) onLearn() else error = true
            }, modifier = Modifier.fillMaxWidth(), gold = true) { UiText("Вернуться к обучению") }
            return@Column
        }
        val id = quiz.ids[quiz.cursor]
        val entry = words.byId[id]
        val runtime = words.runtime
        val mode = runtime?.curriculum?.primaryMode(id)
        if (entry == null || id !in words.eligible) {
            UiText("Сохранённое слово больше недоступно для проверки.")
            return@Column
        }
        val oral = quiz.cursor % 2 == 1 && words.canRecall(id)
        AssessmentProgress(quiz.cursor, quiz.ids.size)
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
        Spacer(Modifier.height(12.dp))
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
                else UiText("Задание недоступно: " + entry.hebrew)
            } else {
                val question = words.legacyBank[id]
                if (question != null) RecognitionQuestion(entry, question, quiz.session.hashCode() + quiz.cursor) { finish(it) }
                else UiText("Задание недоступно: " + entry.hebrew)
            }
        }
    }
}


/** Errors/reveals/skips from the completed check are review targets, never new evidence. */
internal fun reviewMistakeIds(evidence: List<Evidence>): List<String> =
    evidence.filter { it.outcome in setOf(Outcome.INCORRECT, Outcome.TECHNICAL_RETRY,
        Outcome.REVEALED, Outcome.SKIPPED, Outcome.HINTED) }.map { it.wordId }.distinct()

/** Read-only review with its own cursor. No writes to course progress, pending queue,
 * quiz receipts, difficulty, or the learned-word counter. */
@Composable
internal fun CourseReviewScreen(catalog: Catalog, state: CourseState, course: String,
    speech: SpeechAttempt, mistakes: List<String> = emptyList(), autoOpenMistakes: Boolean = false,
    closeLabel: String = "Назад к обучению", directGroup: CourseReviewGroup? = null, onClose: () -> Unit) {
    val speaker = rememberOfflineHebrewSpeaker()
    val words = remember(catalog) { CourseWords(catalog) }
    val groups = remember(state, course, mistakes, catalog, directGroup) {
        val previous = state.reviewGroups(course) { words.byId[it]?.categoryId }
        val relevantErrors = mistakes.filter { it in state.learned }
        val first = if (relevantErrors.isEmpty()) emptyList()
            else listOf(CourseReviewGroup("Ошибки и пропуски", relevantErrors))
        (directGroup?.let { listOf(it) } ?: (first + previous)).map { it.copy(ids = it.ids.filter { id -> id in words.byId && hasLearningCard(id) }) }
            .filter { it.ids.isNotEmpty() }
    }
    var selected by rememberSaveable(course, autoOpenMistakes, directGroup?.title) { mutableIntStateOf(if (directGroup != null || (autoOpenMistakes && groups.firstOrNull()?.title == "Ошибки и пропуски")) 0 else -1) }
    var cursor by rememberSaveable(course, autoOpenMistakes, directGroup?.title) { mutableIntStateOf(0) }
    val group = groups.getOrNull(selected)
    val scroll = rememberScrollState()
    fun stopAudio() { speech.cancel(); speaker.stop() }
    fun back() {
        stopAudio()
        if (directGroup != null) onClose() else if (selected >= 0) { selected = -1; cursor = 0 } else onClose()
    }
    BackHandler { back() }
    LaunchedEffect(selected, cursor) { scroll.scrollTo(0) }
    Column(Modifier.fillMaxSize().testTag("course-review-screen").verticalScroll(scroll).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { back() }) { UiText(if (group == null) closeLabel else "К списку уроков") }
        if (group == null) {
            UiText("Пройденные уроки", style = MaterialTheme.typography.headlineSmall)
            UiText("Повторяй уже изученные слова в любом порядке. Прогресс не изменится.",
                style = MaterialTheme.typography.bodyMedium)
            if (groups.isEmpty()) UiText("Пока нет завершённых уроков.")
            groups.forEachIndexed { index, item ->
                ReferenceButton(onClick = { stopAudio(); selected = index; cursor = 0 },
                    modifier = Modifier.fillMaxWidth().testTag("review-group-" + index)) {
                    UiText(item.title + " · " + item.ids.size + " слов")
                }
            }
            return@Column
        }
        val id = group.ids.getOrNull(cursor)
        val entry = id?.let { words.byId[it] }
        if (entry == null) {
            UiText("Повторение завершено", style = MaterialTheme.typography.headlineSmall)
            ReferenceButton(onClick = { back() }, modifier = Modifier.fillMaxWidth()) { UiText("К списку уроков") }
            return@Column
        }
        UiText(group.title, style = MaterialTheme.typography.titleLarge)
        LessonProgress(cursor, group.ids.size, label = "Повторение", continuous = true)
        fun move(delta: Int) {
            stopAudio()
            cursor = (cursor + delta).coerceIn(0, group.ids.size)
        }
        StudyCardSwipe(onNext = { move(1) }, onPrevious = if (cursor > 0) ({ move(-1) }) else null) {
            key(entry.id) {
                LearningWordCard(entry, words.categories.getValue(entry.categoryId), true, studyContext = state.learned.toSet())
            }
        }
        PronunciationButton(entry, speaker, tag = "review-pronounce")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReferenceButton(onClick = { move(-1) }, enabled = cursor > 0, modifier = Modifier.weight(1f)) { UiText("Предыдущее") }
            ReferenceButton(onClick = { move(1) }, modifier = Modifier.weight(1f)) {
                UiText(if (cursor == group.ids.lastIndex) "Завершить" else "Дальше")
            }
        }
    }
}


private data class CourseMapSnapshot(val state: CourseState, val overview: ProgressOverview, val band: Int)

/** The map is read-only until a learner explicitly opens a new lesson. */
@Composable
internal fun CourseMapScreen(catalog: Catalog, speech: SpeechAttempt, onOpenLesson: (String) -> Unit,
                             onCheck: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val prefs = remember(context) { context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE) }
    val words = remember(catalog) { CourseWords(catalog) }
    val storage = remember(prefs, words) { CoursePreferences(prefs, words.eligible) }
    var retry by remember { mutableIntStateOf(0) }
    var saveError by remember { mutableStateOf(false) }
    val result by produceState<Result<CourseMapSnapshot>?>(null, catalog, retry) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val course = storage.load()
                val ids = catalog.entries.map { it.id }.toSet()
                val viewed = ids.filter { prefs.getLong("viewed_" + it, -1L) >= 0L }.toSet() + course.learned.filter { it in ids }
                val history = ProgressStore(context).read()
                val band = SharedDifficultyStore(context).load(catalog.difficultyBands, history).band
                CourseMapSnapshot(course, ProgressOverview.from(ids, viewed, history), band)
            }
        }
    }
    val snapshot = result?.getOrNull()
    var openedLevel by rememberSaveable { mutableIntStateOf(0) }
    var statsOpen by rememberSaveable { mutableStateOf(false) }
    var reviewKey by rememberSaveable { mutableStateOf<String?>(null) }
    if (snapshot == null) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (result?.isFailure == true) {
                UiText("Не удалось открыть уроки. Учебная история сохранена.")
                ReferenceButton(onClick = { retry++ }) { UiText("Повторить") }
            } else CircularProgressIndicator()
        }
        return
    }
    val course = snapshot.state
    val completed = completedMapLessons(course, catalog.difficultyBands)
    val covered = completed.flatMap { it.group.ids }.toSet()
    val old = course.learned.filter { it !in covered && it in words.eligible }
    val legacyGroups = (1..3).mapNotNull { level ->
        val ids = old.filter { courseLevelForBand(catalog.difficultyBands[it] ?: 1) == level }
        if (ids.isEmpty()) null else MapLesson(CourseReviewGroup("Ранее изученные слова", ids), level)
    }
    val allReviews = completed + legacyGroups
    val review = allReviews.firstOrNull {
        (if (it.group.title.startsWith("Урок ")) it.group.title else "legacy:" + it.level) == reviewKey
    }
    if (review != null) {
        CourseReviewScreen(catalog, course, PERSONAL_COURSE, speech, directGroup = review.group, onClose = { reviewKey = null })
        return
    }
    val preferred = courseLevelForBand(snapshot.band)
    val expanded = if (openedLevel == 0) preferred else openedLevel
    val active = course.lessons.filterValues { !it.finished }
    val reserved = active.values.flatMap { it.ids }.toSet()
    Column(Modifier.fillMaxSize().testTag("course-map-screen").verticalScroll(rememberScrollState())
        .padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        UiText("Мои уроки", style = MaterialTheme.typography.headlineSmall)
        UiText("Твой личный маршрут", style = MaterialTheme.typography.bodyMedium)
        if (saveError) UiText("Не удалось открыть новый урок. Попробуй ещё раз.", color = MaterialTheme.colorScheme.error)
        for (level in 1..3) {
            val scope = courseLevelScope(level)
            val title = listOf("Базовые слова", "Повседневное общение", "Более сложная лексика")[level-1]
            val studied = course.learned.count { courseLevelForBand(catalog.difficultyBands[it] ?: 1) == level }
            val available = words.ordered(scope, snapshot.band).filter { it !in course.learned && it !in reserved }
            val running = active.filter { (key, lesson) -> lessonMapLevel(key, lesson.ids, catalog.difficultyBands) == level }
            val isOpen = expanded == level
            LayeredPanel(Modifier.fillMaxWidth().testTag("course-level-" + level), blue = isOpen,
                frontModifier = Modifier.clickable(role = Role.Button) { openedLevel = if (isOpen) -1 else level }) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        UiText("Уровень " + level, fontSize = 21.sp, color = if (isOpen) Color.White else layerInk)
                        UiText(title, fontSize = 13.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        UiText(if (studied == 0 && running.isNotEmpty()) "В процессе" else if (studied == 0) "Не начат" else "$studied изучено",
                            color = if (isOpen) layerGold else layerInk, fontSize = 15.sp)
                        UiText(if (isOpen) "⌃" else "⌄", color = if (isOpen) layerGold else layerInk, fontSize = 22.sp)
                    }
                }
            }
            fun startNew() {
                saveError = false
                runCatching {
                    val latest = storage.load()
                    val next = latest.startLesson(scope, words.ordered(scope, snapshot.band))
                    check(next.lessons[scope]?.finished == false)
                    if (next != latest) check(storage.save(next))
                }.onSuccess { speech.cancel(); onOpenLesson(scope) }.onFailure { saveError = true }
            }
            if (isOpen) {
                allReviews.filter { it.level == level }.forEach { item ->
                    val key = if (item.group.title.startsWith("Урок ")) item.group.title else "legacy:" + level
                    MapLessonRow(item.group.title, item.group.ids.size.toString() + " слов изучено", "✓",
                        tag = "map-review-" + key, onClick = { reviewKey = key })
                }
                running.forEach { (key, lesson) ->
                    MapLessonRow("Текущий урок", "${lesson.cursor} из ${lesson.ids.size} изучено", "›", active = true,
                        tag = "map-active-" + key, onClick = { speech.cancel(); onOpenLesson(key) })
                }
                if (available.isNotEmpty() && active[scope] == null) {
                    MapLessonRow("Следующий урок", "${minOf(WORDS_PER_LESSON, available.size)} новых слов · ${available.size} доступно",
                        "›", tag = "map-start-" + level, onClick = { startNew() })
                } else if (available.isEmpty() && running.isEmpty()) UiText("Новых карточек пока нет.", Modifier.padding(horizontal = 12.dp))
            } else if (level < preferred && available.isNotEmpty() && active[scope] == null) {
                MapLessonRow("+ ${minOf(WORDS_PER_LESSON, available.size)} новых слов",
                    "${available.size} доступно на уровне", "›", tag = "map-start-" + level, onClick = { startNew() })
            }
        }
        if (course.learned.isNotEmpty()) ReferenceButton(onClick = onCheck, modifier = Modifier.fillMaxWidth()) {
            UiText(if (course.pending.isNotEmpty()) "Проверить изученное (${course.pending.size})" else "Проверка знаний")
        }
        LayeredPanel(Modifier.fillMaxWidth(), frontModifier = Modifier.clickable(role = Role.Button) { statsOpen = !statsOpen }) {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                UiText("Статистика обучения", Modifier.weight(1f), color = layerInk, fontSize = 18.sp)
                UiText(if (statsOpen) "⌃" else "⌄", color = layerInk)
            }
        }
        if (statsOpen) LayeredPanel(Modifier.fillMaxWidth(), depth = 0.dp) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val o = snapshot.overview
                UiText("Проверено переводом: ${o.tested.size} из ${catalog.entries.size} слов")
                UiText("Просмотрено в обучении: ${o.viewed.size}")
                UiText("Узнано дважды с интервалом: ${o.confirmed.size}")
                UiText("Устных совпадений: ${o.spokenMatches.size}")
                UiText("Всего сохранённых ответов: ${o.answers}")
                UiText("Охват проверки не равен проценту знания.", style = MaterialTheme.typography.bodySmall)
            }
        }
        UiText("Маршрут растёт вместе со словарём", Modifier.align(Alignment.CenterHorizontally),
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun MapLessonRow(title: String, detail: String, mark: String, active: Boolean = false,
                         tag: String, onClick: () -> Unit) {
    LayeredPanel(Modifier.fillMaxWidth().padding(horizontal = 10.dp).testTag(tag), blue = active, depth = 5.dp,
        frontModifier = Modifier.clickable(role = Role.Button, onClick = onClick)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                UiText(title, fontSize = 18.sp, color = if (active) Color.White else layerInk)
                UiText(detail, fontSize = 13.sp)
            }
            UiText(mark, color = if (active) layerGold else if (mark == "✓") Color(0xFF36734C) else layerInk, fontSize = 23.sp)
        }
    }
}
