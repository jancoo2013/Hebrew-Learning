package com.jancoo.hebrewlearning

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.draw.clipToBounds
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.launch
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
    UiText(text, modifier, color = color, fontSize = size.sp, textAlign = TextAlign.Center,
        style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Rtl, fontFamily = androidx.compose.ui.text.font.FontFamily.Default), lineHeight = (size + 8).sp)
}

@Composable
internal fun PlacementScreen(entries: List<VocabularyEntry>, difficultyBands: Map<String, Int>,
                             feedbackDelay: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
                             onCancel: (() -> Unit)? = null,
                             runtime: RootRuntime? = null,
                             onComplete: (Int, IntArray, IntArray) -> Unit) {
    var level by rememberSaveable { mutableIntStateOf(0) }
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
            if (onCancel != null) TextButton(onClick = onCancel) { UiText("Отменить проверку") }
            DesignPanel {
                UiText("Как долго ты изучаешь иврит?", Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Normal, textAlign = TextAlign.Center)
                UiText("Укажи свой опыт. Если ещё не изучал иврит, начнём сразу с первого урока. Для остальных — 10 вопросов, чтобы подобрать сложность.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            PlacementCalibration.experienceLabels.forEachIndexed { n, label ->
                val dark = referenceDark()
                val shape = RoundedCornerShape(panelCorner)
                Surface(shape = shape, color = Color.Transparent,
                    modifier = Modifier.fillMaxWidth().selectable(selected = n == level, role = Role.RadioButton, onClick = { level = n })) {
                    Row(Modifier.heightIn(min = 48.dp).clip(shape)
                        .background(skyNeutralSurface(dark))
                        .openCorner(if (n == level) answerGold(dark) else skyAccent(dark), 1f)
                        .padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        val badgeColor = listOf(Color(0xFF549A2D), Color(0xFF8463B6), Color(0xFF168ED0), Color(0xFF70A828), Color(0xFFD39321), Color(0xFF9B6450), Color(0xFF727F91))[n.coerceIn(0,6)]
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                            .background(Brush.verticalGradient(listOf(lerp(badgeColor, Color.White, .24f), badgeColor)))
                            .border(1.dp, badgeColor, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                            Text(listOf("0", "½", "1", "2", "2+")[n], color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Normal)
                        }
                        Spacer(Modifier.width(10.dp))
                        OnGradientSurface(skyNeutralSurface(dark).copy(alpha = 1f)) {
                            UiText(label, Modifier.weight(1f), fontWeight = FontWeight.Normal)
                        }
                        RadioButton(n == level, onClick = null, modifier = Modifier.padding(start = 5.dp),
                            colors = RadioButtonDefaults.colors(selectedColor = answerGold(dark)))
                    }
                }
            }
            ReferenceButton(onClick = { if (level == 0) onComplete(0, intArrayOf(), intArrayOf()) else startQuiz() },
                modifier = Modifier.fillMaxWidth(), gold = true) { UiText(if (level == 0) "Начать обучение" else "Начать проверку") }
        } else {
            val question = questions.getOrNull(index)
            val entry = question?.let { entriesById[it.id] }
            TextButton(onClick = { reset() }) { UiText("Изменить опыт") }
            UiText("Начальная проверка", style = MaterialTheme.typography.headlineSmall)
            UiText(if (completedIds.size < 5) "Оцениваем словарный запас" else "Уточняем стартовую сложность",
                style = MaterialTheme.typography.bodySmall)
            LessonProgress(completedIds.size, PlacementCalibration.MAX_QUESTIONS, label = "Вопрос", continuous = true)
            if (unavailable || questions.size != 5 || question == null || entry == null) {
                UiText("Данные проверки недоступны. Можно начать базовое обучение без оценки.")
                ReferenceButton(onClick = { onComplete(0, intArrayOf(), intArrayOf()) }) { UiText("Начать обучение") }
            } else {
                UiText("Выбери перевод")
                ReferenceWordPrompt(entry.hebrew)
                (question.options + "Не знаю").forEachIndexed { n, label ->
                    DesignAnswer(label, answer == n, n == question.correct, answer >= 0) {
                        if (answer < 0) answer = n
                    }
                }
                if (answer >= 0) {
                    val correct = answer == question.correct
                    UiText(if (correct) "Правильно" else if (answer == question.options.size) "Правильный ответ: " + question.options[question.correct]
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
            UiText("Результат начальной проверки", style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Normal)
            UiText("Рекомендуемая стартовая сложность", style = MaterialTheme.typography.titleMedium)
            UiText(result.suggestedBand.toString() + " из 6", color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Normal, style = MaterialTheme.typography.headlineLarge)
            UiText(when {
                result.answered == 0 -> "Проверка пропущена. Начнём с самых простых слов."
                result.confirmedBand == null -> "Это предварительная рекомендация. Уточним её во время обучения."
                else -> "Проверка подтвердила сложность " + result.confirmedBand + " из 6."
            })
        }
        if (result.answered > 0) DesignPanel {
            UiText("Правильных ответов: " + result.correct + " из " + result.answered)
            UiText("Неверных ответов: " + (result.answered - result.correct - result.unknown))
            UiText("Ответов «Не знаю»: " + result.unknown)
            UiText("Для подтверждения сложности нужно правильно ответить хотя бы на 4 из 5 уточняющих вопросов.",
                style = MaterialTheme.typography.bodySmall)
        }
        DesignPanel {
            UiText("Что это значит", fontWeight = FontWeight.Normal)
            UiText("Это оценка стартовой сложности слов, а не официальный уровень иврита. Приложение будет уточнять её по результатам обучения.")
        }
        ReferenceButton(onClick = onContinue, modifier = Modifier.fillMaxWidth(), gold = true) {
            UiText("Начать обучение")
        }
    }
}

@Composable
internal fun DictionaryDetail(entry: VocabularyEntry, category: VocabularyCategory) {
    val speaker = rememberOfflineHebrewSpeaker()
    LaunchedEffect(entry.id) { speaker.stop() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val example = textCardExamples[entry.id]
        if (example != null) {
            TransparentWordCard(LearningCardWord.from(entry), example, revealed = true)
            PronunciationButton(entry, speaker, tag = "dictionary-pronounce")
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
                OnGradientSurface(Color(0xFFF8D19E)) {
                    HebrewText(ref?.niqqud ?: entry.hebrewWithNiqqud ?: entry.hebrew, Modifier.fillMaxWidth(), 30, ink)
                    UiText(entry.pronunciation, color = ink, textAlign = TextAlign.Center)
                }
            }
        }
        DesignPanel {
            UiText("Перевод", fontWeight = FontWeight.Normal)
            UiText(entry.translation, style = MaterialTheme.typography.headlineSmall)
            if (ref != null) {
                HorizontalDivider()
                UiText("Пример", fontWeight = FontWeight.Normal)
                HebrewText(ref.example, Modifier.fillMaxWidth(), 23)
                UiText(ref.pronunciation, style = MaterialTheme.typography.bodySmall)
                UiText(ref.russian)
            }
            HorizontalDivider()
            PronunciationButton(entry, speaker, tag = "dictionary-pronounce")
        }
    }
}

/** Horizontal paging follows the finger. A rejected drag returns smoothly; a valid
 * drag slides the old card out and the next card in without adding extra gestures. */
@Composable
internal fun StudyCardSwipe(
    onNext: () -> Unit,
    onPrevious: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val next by rememberUpdatedState(onNext)
    val previous by rememberUpdatedState(onPrevious)
    val scope = rememberCoroutineScope()
    var offset by remember { mutableFloatStateOf(0f) }
    var widthPx by remember { mutableIntStateOf(0) }
    var settling by remember { mutableStateOf(false) }

    suspend fun glide(target: Float, duration: Int) {
        animate(offset, target, animationSpec = tween(durationMillis = duration)) { value, _ ->
            offset = value
        }
    }

    fun settle(direction: Int, width: Int) {
        if (settling) return
        settling = true
        scope.launch {
            try {
                if (direction == 0 || width <= 0) glide(0f, 180)
                else {
                    val edge = width.toFloat() * direction
                    glide(edge, 170)
                    // Recompose the card at the opposite edge, then animate it in.
                    if (direction < 0) next() else previous?.invoke()
                    offset = -edge
                    withFrameNanos { }
                    glide(0f, 190)
                }
            } finally {
                offset = 0f
                settling = false
            }
        }
    }

    Box(Modifier.fillMaxWidth().clipToBounds().onSizeChanged { widthPx = it.width }.testTag("study-swipe-card")
        .semantics {
            customActions = buildList {
                add(CustomAccessibilityAction("Следующее слово") {
                    if (!settling) settle(-1, widthPx)
                    true
                })
                if (previous != null) add(CustomAccessibilityAction("Предыдущее слово") {
                    if (!settling) settle(1, widthPx)
                    true
                })
            }
        }
        .pointerInput(Unit) {
            val minimum = 56.dp.toPx()
            var distance = 0f
            var accepted = false
            detectHorizontalDragGestures(
                onDragStart = {
                    accepted = !settling
                    distance = 0f
                    if (accepted) offset = 0f
                },
                onDragCancel = {
                    if (accepted) settle(0, size.width)
                    accepted = false
                },
                onDragEnd = {
                    if (accepted) {
                        val threshold = maxOf(minimum, size.width * .18f)
                        val direction = when {
                            distance <= -threshold -> -1
                            distance >= threshold && previous != null -> 1
                            else -> 0
                        }
                        settle(direction, size.width)
                    }
                    accepted = false
                },
                onHorizontalDrag = { change, amount ->
                    change.consume()
                    if (accepted) {
                        distance += amount
                        val damped = if (distance > 0f && previous == null) distance * .24f else distance
                        offset = damped.coerceIn(-size.width.toFloat(), size.width.toFloat())
                    }
                },
            )
        }) {
        Box(Modifier.fillMaxWidth().graphicsLayer { translationX = offset }) { content() }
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
    if (entries.isEmpty()) { UiText("Нет слов в категории"); return }
    val context = LocalContext.current
    val speaker = rememberOfflineHebrewSpeaker()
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
            UiText("Не удалось загрузить или сохранить учебное занятие.")
            ReferenceButton(onClick = { error = false; retry++ }) { UiText("Повторить") }
            return@Column
        }
        if (currentBand == 0 || ids.isEmpty()) { CircularProgressIndicator(); return@Column }
        if (index >= ids.size) {
            DesignPanel {
                UiText("Занятие завершено", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Normal)
                LessonProgress(ids.size - 1, ids.size)
                UiText("Просмотрено " + ids.size + " слов.")
            }
            ReferenceButton(onClick = {
                if (prefs.edit().remove(sessionKey).remove(positionKey).remove(revealKey).commit()) onDone()
                else error = true
            }, modifier = Modifier.fillMaxWidth()) { UiText("Вернуться к обучению") }
            return@Column
        }
        val entry = byId[ids[index]] ?: return@Column
        LessonProgress(index, ids.size)
        UiText("Текущая сложность: " + currentBand + " из 6", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        fun move(delta: Int) {
            // Ignore a stale gesture or a boundary swipe; only forward navigation records exposure.
            if (ids.getOrNull(index) != entry.id || error) return
            val target = (index + delta).coerceIn(0, ids.size)
            if (target == index) return
            speech.cancel()
            speaker.stop()
            val editor = prefs.edit().putInt(positionKey, target).remove(revealKey)
            if (delta > 0) editor.putLong("viewed_" + entry.id, System.currentTimeMillis())
                .putString("study_last_" + category.id, entry.id)
            if (editor.commit()) index = target else error = true
        }
        StudyCardSwipe(onNext = { move(1) }, onPrevious = if (index > 0) ({ move(-1) }) else null) {
            key(entry.id) { LearningWordCard(entry, category, revealed = true) }
        }
        PronunciationButton(entry, speaker)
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
        UiText("Аудиообразец ещё не добавлен", modifier = Modifier.weight(1f).padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall)
        ReferenceButton(onClick = {
            if (phase == SpeechAttempt.Phase.RECORDING) speech.stop() else {
                denied = false
                if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) { if (canRecord()) speech.start() }
                else { pending = true; permission.launch(Manifest.permission.RECORD_AUDIO) }
            }
        }, enabled = !pending && phase != SpeechAttempt.Phase.LOADING && phase != SpeechAttempt.Phase.RECOGNIZING && state?.playing != true,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { UiText(if (phase == SpeechAttempt.Phase.RECORDING) "Стоп" else "Записать") }
    }
    when (phase) {
        SpeechAttempt.Phase.LOADING -> UiText("Подготовка микрофона")
        SpeechAttempt.Phase.RECORDING -> UiText("Идёт запись")
        SpeechAttempt.Phase.RECOGNIZING -> UiText("Обработка")
        SpeechAttempt.Phase.FINISHED -> { state?.result?.text?.takeIf { it.isNotBlank() }?.let { HebrewText(it, Modifier.fillMaxWidth(), 20) }; if (state?.result?.text.isNullOrBlank()) UiText("Речь не распознана") }
        SpeechAttempt.Phase.IDLE -> if (denied) UiText("Разреши доступ к микрофону") else Unit
    }
    RecordingPlayback(speech, state, alwaysVisible = true)
}
