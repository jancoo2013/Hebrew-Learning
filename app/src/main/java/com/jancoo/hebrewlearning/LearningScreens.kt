package com.jancoo.hebrewlearning

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jancoo.hebrewlearning.adaptive.NewWordDifficulty
import com.jancoo.hebrewlearning.asr.SpeechAttempt
import com.jancoo.hebrewlearning.data.VocabularyCategory
import com.jancoo.hebrewlearning.data.VocabularyEntry

/** Feedback remains legible in both themes and is accompanied by text. */
@Composable
internal fun answerFeedback(correct: Boolean, selected: Boolean, answered: Boolean): Pair<Color, Color> =
    when {
        answered && correct -> Color(0xFFB9EDC5) to Color(0xFF143D2E)
        answered && selected -> Color(0xFFF8CDD0) to Color(0xFF751B24)
        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

@Composable
internal fun HebrewText(text: String, modifier: Modifier = Modifier, size: Int = 24, color: Color = MaterialTheme.colorScheme.onSurface) {
    Text(text, modifier, color = color, fontSize = size.sp, textAlign = TextAlign.Center,
        style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Rtl), lineHeight = (size + 8).sp)
}

@Composable
internal fun PlacementScreen(entries: List<VocabularyEntry>, difficultyBands: Map<String, Int>,
                             feedbackDelay: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
                             onCancel: (() -> Unit)? = null,
                             runtime: RootRuntime? = null,
                             onComplete: (Int, IntArray, IntArray) -> Unit) {
    var level by rememberSaveable { mutableIntStateOf(0) }
    var exampleIndices by rememberSaveable { mutableStateOf(Placement.newExampleIndices()) }
    var testing by rememberSaveable { mutableStateOf(false) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var answer by rememberSaveable { mutableIntStateOf(-1) }
    var completedIds by rememberSaveable { mutableStateOf(IntArray(0)) }
    var completedResults by rememberSaveable { mutableStateOf(IntArray(0)) }
    var quizIds by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var previousIds by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var quizSeed by rememberSaveable { mutableLongStateOf(0L) }
    var unavailable by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("heb_ui", android.content.Context.MODE_PRIVATE) }
    val bank = remember(entries, runtime) { placementQuestions(entries, runtime) }
    val entriesById = remember(entries) { entries.associateBy { it.id } }
    val legacyBank = remember(entries) { RecognitionBank.questions(entries) }
    val questions = remember(quizIds, quizSeed, bank, legacyBank) {
        PlacementQuiz.restore(quizIds, bank + legacyBank.filterKeys { it in quizIds && it !in bank }, quizSeed)
    }

    fun reset() {
        testing = false; index = 0; answer = -1; unavailable = false
        completedIds = IntArray(0); completedResults = IntArray(0); quizIds = arrayListOf()
    }
    fun loadRound(plan: PlacementDecision.Probe, used: IntArray) {
        val picked = runCatching {
            AdaptivePlacement.pick(plan, entries, difficultyBands, bank.keys,
                used.map(AdaptivePlacement::wordId).toSet(), previousIds.toSet())
        }
        index = 0; answer = -1
        if (picked.isSuccess) {
            quizIds = ArrayList(picked.getOrThrow())
            quizSeed = kotlin.random.Random.nextLong()
            unavailable = false
        } else {
            quizIds = arrayListOf()
            unavailable = true
        }
    }
    fun startQuiz() {
        reset()
        previousIds = ArrayList(prefs.getString("placement_v2_last_quiz_" + level, null)
            ?.split(',')?.filter { it.isNotBlank() }.orEmpty())
        testing = true
        loadRound(PlacementCalibration.start(level) as PlacementDecision.Probe, IntArray(0))
    }
    BackHandler(enabled = testing) { reset() }
    val placementScroll = rememberScrollState()
    LaunchedEffect(testing, index, quizIds) { placementScroll.scrollTo(0) }
    Column(Modifier.fillMaxSize().verticalScroll(placementScroll).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!testing) {
            if (onCancel != null) TextButton(onClick = onCancel) { Text("Отменить проверку") }
            DesignPanel {
                Text("Какой у тебя уровень иврита?", Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text("Выбери свой примерный уровень. Первые 5 вопросов помогут оценить словарный запас, ещё 5 уточнят стартовую сложность.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(onClick = { exampleIndices = Placement.newExampleIndices(exampleIndices) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Перезагрузить тест") }
            AdaptivePlacement.labels.forEachIndexed { n, label ->
                Surface(shape = RoundedCornerShape(17.dp),
                    color = if (referenceDark()) Color.Transparent else if (n == level) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    shadowElevation = if (n == level) 5.dp else 2.dp,
                    modifier = Modifier.fillMaxWidth().selectable(selected = n == level, role = Role.RadioButton, onClick = { level = n }).then(if (n == level) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)) else Modifier)) {
                    Row(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(17.dp))
                        .background(if (referenceDark() && n == level) Brush.verticalGradient(listOf(Color(0xFF324E59), Color(0xFF19282F))) else referenceSurfaceBrush())
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = .5f), RoundedCornerShape(17.dp))
                        .padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        val badgeColor = listOf(Color(0xFF549A2D), Color(0xFF8463B6), Color(0xFF168ED0), Color(0xFF70A828), Color(0xFFD39321), Color(0xFF9B6450), Color(0xFF727F91))[n.coerceIn(0,6)]
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                            .background(Brush.verticalGradient(listOf(lerp(badgeColor, Color.White, .24f), badgeColor)))
                            .border(1.dp, badgeColor, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                            Text(when (n) { 0 -> "✦"; 5 -> "?"; else -> listOf("א", "ב", "ג", "ד")[n-1] }, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) { Text(label, fontWeight = if (n == level) FontWeight.Bold else FontWeight.Medium); if (n in 1..4) HebrewText("(${Placement.examplePools[n][exampleIndices[n]]})", Modifier.fillMaxWidth(), 17) }
                        RadioButton(n == level, onClick = null, modifier = Modifier.padding(start = 5.dp))
                    }
                }
            }
            ReferenceButton(onClick = { if (level == 0) onComplete(0, intArrayOf(), intArrayOf()) else startQuiz() },
                modifier = Modifier.fillMaxWidth(), gold = true) { Text(if (level == 0) "Начать обучение" else "Начать проверку") }
        } else {
            val question = questions.getOrNull(index)
            val entry = question?.let { entriesById[it.id] }
            TextButton(onClick = { reset() }) { Text("Выбор уровня") }
            Text("Начальная проверка", style = MaterialTheme.typography.headlineSmall)
            Text(if (completedIds.size < 5) "Оцениваем словарный запас" else "Уточняем стартовую сложность",
                style = MaterialTheme.typography.bodySmall)
            LessonProgress(completedIds.size, PlacementCalibration.MAX_QUESTIONS, label = "Вопрос", continuous = true)
            if (unavailable || questions.size != 5 || question == null || entry == null) {
                Text("Данные проверки недоступны. Можно начать базовое обучение без оценки.")
                Button(onClick = { onComplete(0, intArrayOf(), intArrayOf()) }) { Text("Начать обучение") }
            } else {
                Text("Выбери перевод")
                ReferenceWordPrompt(entry.hebrew)
                (question.options + "Не знаю").forEachIndexed { n, label ->
                    DesignAnswer(label, answer == n, n == question.correct, answer >= 0) {
                        if (answer < 0) answer = n
                    }
                }
                if (answer >= 0) {
                    val correct = answer == question.correct
                    Text(if (correct) "Правильно" else if (answer == question.options.size) "Правильный ответ: " + question.options[question.correct]
                        else "Неверно. Правильный ответ: " + question.options[question.correct],
                        color = if (correct) Color(0xFFA4D66B) else MaterialTheme.colorScheme.onSurface)
                    LaunchedEffect(level, quizIds, index, answer) {
                        feedbackDelay(PlacementCalibration.feedbackMs(correct))
                        val nextIds = completedIds + question.id.removePrefix("he-").toInt()
                        val nextResults = completedResults + when {
                            correct -> 1
                            answer == question.options.size -> PlacementCalibration.UNKNOWN
                            else -> 0
                        }
                        if (index < 4) {
                            completedIds = nextIds; completedResults = nextResults
                            index++; answer = -1
                        } else {
                            val decision = runCatching {
                                PlacementCalibration.replay(level, nextIds, nextResults, difficultyBands, bank.keys + legacyBank.keys)
                            }.getOrNull()
                            when (decision) {
                                is PlacementDecision.Done -> {
                                    prefs.edit().putString("placement_v2_last_quiz_" + level,
                                        nextIds.map(AdaptivePlacement::wordId).joinToString(",")).apply()
                                    onComplete(level, nextIds, nextResults)
                                }
                                is PlacementDecision.Probe -> {
                                    completedIds = nextIds; completedResults = nextResults
                                    loadRound(decision, nextIds)
                                }
                                null -> { unavailable = true; answer = -1 }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlacementResultScreen(result: AdaptivePlacementResult, onContinue: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DesignPanel {
            Text("Результат начальной проверки", style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold)
            Text("Рекомендуемая стартовая сложность", style = MaterialTheme.typography.titleMedium)
            Text(result.suggestedBand.toString() + " из 6", color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineLarge)
            Text(when {
                result.answered == 0 -> "Проверка пропущена. Начнём с самых простых слов."
                result.confirmedBand == null -> "Это предварительная рекомендация. Уточним её во время обучения."
                else -> "Проверка подтвердила сложность " + result.confirmedBand + " из 6."
            })
        }
        if (result.answered > 0) DesignPanel {
            Text("Правильных ответов: " + result.correct + " из " + result.answered)
            Text("Неверных ответов: " + (result.answered - result.correct - result.unknown))
            Text("Ответов «Не знаю»: " + result.unknown)
            Text("Для подтверждения сложности нужно правильно ответить хотя бы на 4 из 5 уточняющих вопросов.",
                style = MaterialTheme.typography.bodySmall)
        }
        DesignPanel {
            Text("Что это значит", fontWeight = FontWeight.Bold)
            Text("Это оценка стартовой сложности слов, а не официальный уровень иврита. Приложение будет уточнять её по результатам обучения.")
        }
        ReferenceButton(onClick = onContinue, modifier = Modifier.fillMaxWidth(), gold = true) {
            Text("Начать обучение")
        }
    }
}

@Composable
internal fun DictionaryDetail(entry: VocabularyEntry, category: VocabularyCategory) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val example = textCardExamples[entry.id]
        if (example != null) {
            TransparentWordCard(LearningCardWord.from(entry), example, revealed = true)
            DesignPanel {
                Text("Озвучивание образца пока недоступно.", style = MaterialTheme.typography.bodySmall)
            }
            return@Column
        }
        val ref = cardReferences[entry.id]
        val art = learningCardArt(entry.id)
        val shape = RoundedCornerShape(24.dp)
        val ink = Color(0xFF202627)
        Row(Modifier.fillMaxWidth().then(if (referenceDark()) Modifier.referenceGlow(Color(0xFFFFC36B), 24.dp, .65f) else Modifier).clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFFFFE8C6), lerp(Color(category.backgroundColor), Color(0xFFF8D19E), if (entry.id == "he-196") .95f else .65f))))
            .border(1.5.dp, Color(0xFFFFD28A), shape).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (art != null) Image(painterResource(art), null,
                Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(15.dp)), contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                HebrewText(ref?.niqqud ?: entry.hebrewWithNiqqud ?: entry.hebrew, Modifier.fillMaxWidth(), 30, ink)
                Text(entry.pronunciation, color = ink, textAlign = TextAlign.Center)
            }
        }
        DesignPanel {
            Text("Перевод", fontWeight = FontWeight.SemiBold)
            Text(entry.translation, style = MaterialTheme.typography.headlineSmall)
            if (ref != null) {
                HorizontalDivider()
                Text("Пример", fontWeight = FontWeight.SemiBold)
                HebrewText(ref.example, Modifier.fillMaxWidth(), 23)
                Text(ref.pronunciation, style = MaterialTheme.typography.bodySmall)
                Text(ref.russian)
            }
            HorizontalDivider()
            Text("Озвучивание образца пока недоступно.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Only the study card accepts horizontal paging; vertical scrolling and speech controls stay independent. */
@Composable
internal fun StudyCardSwipe(
    onNext: () -> Unit,
    onPrevious: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val next by rememberUpdatedState(onNext)
    val previous by rememberUpdatedState(onPrevious)
    Box(Modifier.fillMaxWidth().testTag("study-swipe-card")
        .semantics {
            customActions = buildList {
                add(CustomAccessibilityAction("Следующее слово") { next(); true })
                if (previous != null) add(CustomAccessibilityAction("Предыдущее слово") {
                    previous?.invoke(); true
                })
            }
        }
        .pointerInput(Unit) {
            val threshold = 56.dp.toPx()
            var distance = 0f
            detectHorizontalDragGestures(
                onDragStart = { distance = 0f },
                onDragCancel = { distance = 0f },
                onDragEnd = {
                    when {
                        distance <= -threshold -> next()
                        distance >= threshold -> previous?.invoke()
                    }
                    distance = 0f
                },
                onHorizontalDrag = { change, amount ->
                    change.consume()
                    distance += amount
                },
            )
        }) {
        content()
    }
}

@Composable
internal fun StudySession(
    category: VocabularyCategory,
    entries: List<VocabularyEntry>,
    speech: SpeechAttempt,
    canRecord: () -> Boolean,
    difficultyBands: Map<String, Int>,
    allCatalogIds: Set<String> = difficultyBands.keys,
    onDone: () -> Unit,
) {
    if (entries.isEmpty()) { Text("Нет слов в категории"); return }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("heb_ui", android.content.Context.MODE_PRIVATE) }
    val store = remember(context.applicationContext) { com.jancoo.hebrewlearning.adaptive.ProgressStore(context.applicationContext) }
    val difficultyStore = remember(context.applicationContext) {
        com.jancoo.hebrewlearning.adaptive.SharedDifficultyStore(context.applicationContext)
    }
    var currentBand by remember { mutableIntStateOf(0) }
    // Existing saved queues remain resumable; only new queues use the new level.
    val byId = remember(entries) { entries.associateBy { it.id } }
    val sessionKey = "study_queue_" + category.id
    val positionKey = "study_pos_" + category.id
    val revealKey = "study_reveal_" + category.id
    var ids by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var error by remember { mutableStateOf(false) }
    var retry by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(retry) {
        val level = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { difficultyStore.load(difficultyBands).band }
        }
        if (level.isFailure) {
            error = true
            return@LaunchedEffect
        }
        currentBand = level.getOrThrow()
        if (ids.isEmpty()) {
            val saved = prefs.getString(sessionKey, null)?.split(',')?.filter { it in byId }.orEmpty()
            if (saved.isNotEmpty()) {
                index = prefs.getInt(positionKey, 0).coerceIn(0, saved.size)
                ids = ArrayList(saved)
            } else {
                val bandForQueue = level.getOrThrow()
                val preferred = difficultyBands.filterValues { it == bandForQueue }.keys
                val originalOrder = entries.filter { hasLearningCard(it.id) }.sortedBy {
                    when { it.id in preferred -> 0; it.id in cardReferences -> 1; else -> 2 }
                }.map { it.id }
                val planned = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        val viewed = originalOrder.mapNotNull { id ->
                            prefs.getLong("viewed_" + id, -1L).takeIf { it >= 0 }?.let { id to it }
                        }.toMap()
                        val legacy = prefs.getInt("study_" + category.id, 0).coerceIn(0, originalOrder.lastIndex)
                        val rotated = originalOrder.drop(legacy) + originalOrder.take(legacy)
                        val history = store.read()
                        val now = System.currentTimeMillis()
                        val ready = com.jancoo.hebrewlearning.adaptive.StoryReadiness.refresh(context, allCatalogIds, history)
                        val focus = com.jancoo.hebrewlearning.adaptive.StoryPolicy.focus(allCatalogIds, history, ready, now)
                        com.jancoo.hebrewlearning.adaptive.StudyPlanner.plan(
                            rotated, history, viewed, preferred, now,
                            prefs.getString("study_last_" + category.id, null),
                            difficultyBands.takeIf { it.isNotEmpty() }?.let {
                                NewWordDifficulty(it, bandForQueue, fixedTarget = bandForQueue)
                            }, focus
                        )
                    }
                }
                if (planned.isSuccess && planned.getOrThrow().isNotEmpty()) {
                    val next = planned.getOrThrow()
                    if (prefs.edit().putString(sessionKey, next.joinToString(",")).putInt(positionKey, 0).remove(revealKey).commit()) {
                        index = 0; ids = ArrayList(next)
                    } else error = true
                } else error = true
            }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (error) {
            Text("Не удалось загрузить или сохранить учебное занятие.")
            Button(onClick = { error = false; retry++ }) { Text("Повторить") }
            return@Column
        }
        if (currentBand == 0 || ids.isEmpty()) { CircularProgressIndicator(); return@Column }
        if (index >= ids.size) {
            DesignPanel {
                Text("Занятие завершено", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                LessonProgress(ids.size - 1, ids.size)
                Text("Просмотрено " + ids.size + " слов.")
            }
            Button(onClick = {
                if (prefs.edit().remove(sessionKey).remove(positionKey).remove(revealKey).commit()) onDone()
                else error = true
            }, modifier = Modifier.fillMaxWidth()) { Text("Вернуться к обучению") }
            return@Column
        }
        val entry = byId[ids[index]] ?: return@Column
        LessonProgress(index, ids.size)
        Text("Текущая сложность: " + currentBand + " из 6", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        fun move(delta: Int) {
            // Ignore a stale gesture or a boundary swipe; only forward navigation records exposure.
            if (ids.getOrNull(index) != entry.id || error) return
            val target = (index + delta).coerceIn(0, ids.size)
            if (target == index) return
            speech.cancel()
            val editor = prefs.edit().putInt(positionKey, target).remove(revealKey)
            if (delta > 0) editor.putLong("viewed_" + entry.id, System.currentTimeMillis())
                .putString("study_last_" + category.id, entry.id)
            if (editor.commit()) index = target else error = true
        }
        key(entry.id) {
            StudyCardSwipe(onNext = { move(1) }, onPrevious = if (index > 0) ({ move(-1) }) else null) {
                LearningWordCard(entry, category, revealed = true)
            }
        }
        key(entry.id) { DesignPanel { StudySpeech(speech, canRecord) } }
    }
}

@Composable
internal fun StudySpeech(speech: SpeechAttempt, canRecord: () -> Boolean) {
    var state by remember { mutableStateOf<SpeechAttempt.State?>(null) }
    var pending by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pending = false; denied = !granted; if (granted && canRecord()) speech.start()
    }
    DisposableEffect(speech) { speech.observe { state = it }; onDispose { speech.detach() } }
    val phase = state?.phase ?: SpeechAttempt.Phase.IDLE
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Аудиообразец ещё не добавлен", modifier = Modifier.weight(1f).padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall)
        Button(onClick = {
            if (phase == SpeechAttempt.Phase.RECORDING) speech.stop() else {
                denied = false
                if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) { if (canRecord()) speech.start() }
                else { pending = true; permission.launch(Manifest.permission.RECORD_AUDIO) }
            }
        }, enabled = !pending && phase != SpeechAttempt.Phase.LOADING && phase != SpeechAttempt.Phase.RECOGNIZING && state?.playing != true,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(if (phase == SpeechAttempt.Phase.RECORDING) "Стоп" else "Записать") }
    }
    when (phase) {
        SpeechAttempt.Phase.LOADING -> Text("Подготовка микрофона")
        SpeechAttempt.Phase.RECORDING -> Text("Идёт запись")
        SpeechAttempt.Phase.RECOGNIZING -> Text("Обработка")
        SpeechAttempt.Phase.FINISHED -> { state?.result?.text?.takeIf { it.isNotBlank() }?.let { HebrewText(it, Modifier.fillMaxWidth(), 20) }; if (state?.result?.text.isNullOrBlank()) Text("Речь не распознана") }
        SpeechAttempt.Phase.IDLE -> if (denied) Text("Разреши доступ к микрофону") else Unit
    }
    RecordingPlayback(speech, state, alwaysVisible = true)
}
