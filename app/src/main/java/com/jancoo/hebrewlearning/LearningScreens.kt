package com.jancoo.hebrewlearning

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
                             onComplete: (Int, IntArray, IntArray) -> Unit) {
    var level by rememberSaveable { mutableIntStateOf(0) }
    var exampleIndices by rememberSaveable { mutableStateOf(Placement.newExampleIndices()) }
    var testing by rememberSaveable { mutableStateOf(false) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var answers by rememberSaveable { mutableStateOf(IntArray(5) { -1 }) }
    var answer by rememberSaveable { mutableIntStateOf(-1) }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("heb_ui", android.content.Context.MODE_PRIVATE) }
    val bank = remember(entries) { RecognitionBank.questions(entries) }
    var quizIds by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var quizSeed by rememberSaveable { mutableLongStateOf(0L) }
    val questions = remember(quizIds, quizSeed, bank) { PlacementQuiz.restore(quizIds, bank, quizSeed) }
    fun startQuiz() {
        val key = "placement_last_quiz_" + level
        val previous = prefs.getString(key, null)?.split(',')?.toSet().orEmpty()
        quizIds = ArrayList(PlacementQuiz.pick(level, bank, difficultyBands, previous))
        quizSeed = kotlin.random.Random.nextLong()
        prefs.edit().putString(key, quizIds.joinToString(",")).apply()
        testing = true
        index = 0
        answers = IntArray(5) { -1 }
        answer = -1
    }
    val entriesById = remember(entries) { entries.associateBy { it.id } }
    BackHandler(enabled = testing) { testing = false; index = 0; answers = IntArray(5) { -1 }; answer = -1 }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!testing) {
            Text("С чего начнём?", style = MaterialTheme.typography.headlineSmall)
            Text("Выбери самый сложный пример, который можешь прочитать и понять.")
            OutlinedButton(onClick = { exampleIndices = Placement.newExampleIndices(exampleIndices) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Перезагрузить тест") }
            Placement.labels.forEachIndexed { n, label ->
                Surface(shape = RoundedCornerShape(12.dp), tonalElevation = if (n == level) 4.dp else 0.dp,
                    modifier = Modifier.fillMaxWidth().selectable(selected = n == level, role = Role.RadioButton, onClick = { level = n }).then(if (n == level) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)) else Modifier)) {
                    Row(Modifier.heightIn(min = 48.dp).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(n == level, onClick = null, modifier = Modifier.padding(end = 8.dp))
                        Column(Modifier.weight(1f)) { Text(label); if (n != 0) HebrewText("(${Placement.examplePools[n][exampleIndices[n]]})", Modifier.fillMaxWidth(), 17) }
                    }
                }
            }
            Button(onClick = { if (level == 0) onComplete(0, intArrayOf(), intArrayOf()) else startQuiz() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(if (level == 0) "Начать обучение" else "К пяти вопросам") }
        } else {
            val question = questions.getOrNull(index)
            val entry = question?.let { entriesById[it.id] }
            TextButton(onClick = { testing = false; index = 0; answers = IntArray(5) { -1 }; answer = -1 }) { Text("Выбор уровня") }
            Text("Начальная проверка", style = MaterialTheme.typography.headlineSmall)
            Text("Слово ${index + 1} из 5")
            if (questions.size != 5 || question == null || entry == null) {
                Text("Данные проверки недоступны. Начни с базового обучения.")
                Button(onClick = { onComplete(0, intArrayOf(), intArrayOf()) }) { Text("Начать обучение") }
            } else {
                Text("Выбери перевод")
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { HebrewText(entry.hebrew, Modifier.fillMaxWidth().padding(18.dp), 38) }
                question.options.forEachIndexed { n, label ->
                    val feedback = answerFeedback(n == question.correct, n == answer, answer >= 0)
                    Surface(shape = RoundedCornerShape(12.dp), color = feedback.first, contentColor = feedback.second,
                        modifier = Modifier.fillMaxWidth().selectable(selected = answer == n, enabled = answer < 0,
                            role = Role.RadioButton, onClick = { if (answer < 0) answer = n })) {
                        Row(Modifier.heightIn(min = 48.dp).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(answer == n, onClick = null, enabled = answer < 0, modifier = Modifier.padding(end = 8.dp))
                            Text(label)
                        }
                    }
                }
                if (answer >= 0) {
                    Text(if (answer == question.correct) "Правильно" else "Правильный ответ: " + question.options[question.correct])
                    LaunchedEffect(level, index, answer) {
                        kotlinx.coroutines.delay(2000L)
                        val next = answers.copyOf().apply { this[index] = answer }
                        answers = next
                        if (index == questions.lastIndex) {
                            val wordNumbers = questions.map { it.id.removePrefix("he-").toInt() }.toIntArray()
                            val results = questions.mapIndexed { n, q -> if (next[n] == q.correct) 1 else 0 }.toIntArray()
                            onComplete(level, wordNumbers, results)
                        }
                        else { index++; answer = -1 }
                    }
                }
            }
        }
    }
}

@Composable
internal fun WordCard(entry: VocabularyEntry, category: VocabularyCategory, revealed: Boolean) {
    val ref = cardReferences[entry.id]
    val ink = Color(0xFF101820)
    val bg = Color(category.backgroundColor)
    val pale = androidx.compose.ui.graphics.lerp(bg, Color.White, 0.65f)
    Surface(shape = RoundedCornerShape(16.dp), color = bg, contentColor = ink,
        modifier = Modifier.fillMaxWidth().border(1.dp, Color(category.borderColor), RoundedCornerShape(16.dp))) {
        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            HebrewText(ref?.niqqud ?: entry.hebrewWithNiqqud ?: entry.hebrew, Modifier.fillMaxWidth(), 38, ink)
            Text(entry.pronunciation, color = ink, textAlign = TextAlign.Center)
            if (ref != null) Image(painterResource(ref.image), contentDescription = null,
                modifier = Modifier.fillMaxWidth().heightIn(max = 148.dp).aspectRatio(540f / 255f), contentScale = ContentScale.Fit)
            if (revealed) {
                Text(listOfNotNull(entry.translation, ref?.english).joinToString(" · "), color = ink, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                if (ref != null) Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), color = pale, contentColor = ink) {
                    Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        HebrewText(ref.example, Modifier.fillMaxWidth(), 20, ink)
                        Text(ref.pronunciation, color = ink, textAlign = TextAlign.Center, fontSize = 13.sp)
                        Text(ref.russian, color = ink, textAlign = TextAlign.Center)
                        Text(ref.englishExample, color = ink, textAlign = TextAlign.Center, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun DictionaryDetail(entry: VocabularyEntry, category: VocabularyCategory) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        WordCard(entry, category, true)
        Text("Озвучивание образца будет доступно после интеграции локальных аудиоматериалов.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun StudySession(
    category: VocabularyCategory,
    entries: List<VocabularyEntry>,
    speech: SpeechAttempt,
    canRecord: () -> Boolean,
    difficultyBands: Map<String, Int>,
    onDone: () -> Unit,
) {
    if (entries.isEmpty()) { Text("Нет слов в категории"); return }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("heb_ui", android.content.Context.MODE_PRIVATE) }
    val store = remember(context.applicationContext) { com.jancoo.hebrewlearning.adaptive.ProgressStore(context.applicationContext) }
    val band = prefs.getInt("placement_band", 0)
    val difficulty = remember(difficultyBands, band) {
        difficultyBands.takeIf { it.isNotEmpty() }?.let {
            NewWordDifficulty(it, band)
        }
    }
    val preferred = remember(band) { Placement.preferredIds(band) }
    val byId = remember(entries) { entries.associateBy { it.id } }
    val originalOrder = remember(entries, preferred) { entries.sortedBy { when { it.id in preferred -> 0; it.id in cardReferences -> 1; else -> 2 } }.map { it.id } }
    val sessionKey = "study_queue_" + category.id
    val positionKey = "study_pos_" + category.id
    val revealKey = "study_reveal_" + category.id
    var ids by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var revealed by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var retry by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(retry) {
        if (ids.isEmpty()) {
            val saved = prefs.getString(sessionKey, null)?.split(',')?.filter { it in byId }.orEmpty()
            if (saved.isNotEmpty()) {
                index = prefs.getInt(positionKey, 0).coerceIn(0, saved.size)
                revealed = prefs.getBoolean(revealKey, false)
                ids = ArrayList(saved)
            } else {
                val planned = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        val viewed = originalOrder.mapNotNull { id ->
                            prefs.getLong("viewed_" + id, -1L).takeIf { it >= 0 }?.let { id to it }
                        }.toMap()
                        val legacy = prefs.getInt("study_" + category.id, 0).coerceIn(0, originalOrder.lastIndex)
                        val rotated = originalOrder.drop(legacy) + originalOrder.take(legacy)
                        com.jancoo.hebrewlearning.adaptive.StudyPlanner.plan(
                            rotated, store.read(), viewed, preferred, System.currentTimeMillis(),
                            prefs.getString("study_last_" + category.id, null), difficulty
                        )
                    }
                }
                if (planned.isSuccess && planned.getOrThrow().isNotEmpty()) {
                    val next = planned.getOrThrow()
                    if (prefs.edit().putString(sessionKey, next.joinToString(",")).putInt(positionKey, 0).putBoolean(revealKey, false).commit()) {
                        index = 0; revealed = false; ids = ArrayList(next)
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
        if (ids.isEmpty()) { CircularProgressIndicator(); return@Column }
        if (index >= ids.size) {
            Text("Занятие завершено", style = MaterialTheme.typography.headlineSmall)
            Text("Просмотрено " + ids.size + " слов.")
            Button(onClick = {
                if (prefs.edit().remove(sessionKey).remove(positionKey).remove(revealKey).commit()) onDone()
                else error = true
            }, modifier = Modifier.fillMaxWidth()) { Text("Вернуться к обучению") }
            return@Column
        }
        val entry = byId[ids[index]] ?: return@Column
        Text("Слово " + (index + 1) + " из " + ids.size, style = MaterialTheme.typography.bodySmall)
        WordCard(entry, category, revealed)
        key(entry.id) { StudySpeech(speech, canRecord) }
        Button(onClick = {
            if (!revealed) {
                if (prefs.edit().putBoolean(revealKey, true).commit()) revealed = true else error = true
            } else {
                speech.cancel()
                if (prefs.edit().putLong("viewed_" + entry.id, System.currentTimeMillis())
                    .putString("study_last_" + category.id, entry.id)
                    .putInt(positionKey, index + 1).putBoolean(revealKey, false).commit()) {
                    index++; revealed = false
                } else error = true
            }
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(if (revealed) "Следующее слово" else "Показать перевод") }
    }
}

@Composable
private fun StudySpeech(speech: SpeechAttempt, canRecord: () -> Boolean) {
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
    RecordingPlayback(speech, state)
}
