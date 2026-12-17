package com.jancoo.hebrewlearning

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jancoo.hebrewlearning.adaptive.*
import com.jancoo.hebrewlearning.data.Catalog
import com.jancoo.hebrewlearning.data.VocabularyCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class ResumeLesson(val category: VocabularyCategory, val completed: Int, val total: Int, val lastViewed: Long)
private data class HomeProgress(val tested: Set<String>, val recognized: Set<String>, val resume: ResumeLesson?, val band: Int, val chapter: ChapterProgress)

@Composable
internal fun LearningHome(catalog: Catalog, onOpen: (String) -> Unit, onProgress: () -> Unit, onSettings: () -> Unit, onPersonal: () -> Unit = {}) {
    val context = LocalContext.current
    var retry by remember { mutableIntStateOf(0) }
    val progress by produceState<Result<HomeProgress>?>(null, catalog, retry) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val prefs = context.getSharedPreferences("heb_ui", android.content.Context.MODE_PRIVATE)
                val history = ProgressStore(context.applicationContext).read()
                val valid = catalog.entries.map { it.id }.toSet()
                val ready = StoryReadiness.refresh(context, valid, history)
                val tested = history.filter {
                    it.wordId in valid && it.skill == Skill.RECOGNITION &&
                        it.outcome in setOf(Outcome.CORRECT, Outcome.INCORRECT)
                }.map { it.wordId }.toSet()
                val recognized = ReviewPolicy.states(history).filter { (key, state) ->
                    key.first in valid && key.second == Skill.RECOGNITION && state.streak >= 2
                }.keys.map { it.first }.toSet()
                val resume = catalog.categories.mapNotNull { category ->
                    val validIds = catalog.entries.filter { it.categoryId == category.id }.map { it.id }.toSet()
                    val queue = prefs.getString("study_queue_" + category.id, null)
                        ?.split(',')?.filter { it in validIds }?.distinct().orEmpty()
                    val position = prefs.getInt("study_pos_" + category.id, 0).coerceIn(0, queue.size)
                    if (queue.isEmpty() || position >= queue.size) null
                    else ResumeLesson(category, position, queue.size,
                        queue.maxOf { prefs.getLong("viewed_" + it, 0L) })
                }.maxByOrNull { it.lastViewed }
                val band = SharedDifficultyStore(context.applicationContext).load(catalog.difficultyBands, history).band
                HomeProgress(tested, recognized, resume, band, ChapterProgressPolicy.calculate(valid, recognized, ready))
            }
        }
    }
    val current = progress?.getOrNull()
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.2f
    val fontScale = LocalDensity.current.fontScale
    val scroll = rememberScrollState()
    val categoriesRequester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    var difficultyOpen by remember { mutableStateOf(false) }
    var manualBand by remember { mutableStateOf<Int?>(null) }
    var manualBusy by remember { mutableStateOf(false) }
    var manualError by remember { mutableStateOf(false) }
    val shownBand = manualBand ?: current?.band
    if (difficultyOpen && shownBand != null) DifficultyDialog(shownBand, !manualBusy, { requested ->
        if (!manualBusy) {
            manualBusy = true
            manualError = false
            scope.launch {
                val result = withContext(Dispatchers.IO) { runCatching {
                    SharedDifficultyStore(context.applicationContext).manual(catalog.difficultyBands, requested).band
                } }
                result.onSuccess { manualBand = it; retry++ }.onFailure { manualError = true }
                manualBusy = false
            }
        }
    }, { difficultyOpen = false })
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(if (dark) 7.dp else 12.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = if (dark) 10.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(if (dark) 7.dp else 12.dp)) {
            JourneyHeader(shownBand, onSettings, onDifficulty = { if (shownBand != null) difficultyOpen = true }, chapter = current?.chapter)
            if (manualError) Text("Не удалось сохранить сложность. Попробуй ещё раз.", color = MaterialTheme.colorScheme.error)
            Button(onClick = onPersonal, enabled = current != null, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text("Продолжить обучение", fontWeight = FontWeight.Bold)
            }
            JourneyScene(onWords = onPersonal, wordsActionLabel = "Слова — персональное обучение")
            TextButton(onClick = { scope.launch { categoriesRequester.bringIntoView() } }, modifier = Modifier.fillMaxWidth()) {
                Text("Самостоятельное обучение по категориям")
            }
            ProgressPanel(catalog.entries.size, current, progress?.isFailure == true, dark, onProgress) { retry++ }
            current?.resume?.let { lesson ->
                Surface(
                    onClick = { onOpen(lesson.category.id) },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(painterResource(categoryIcon(lesson.category.id)), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Продолжить занятие по категории", fontWeight = FontWeight.Bold)
                            Text(lesson.category.title + " · " + lesson.completed + "/" + lesson.total, style = MaterialTheme.typography.bodySmall)
                        }
                        Text("›", color = MaterialTheme.colorScheme.primary, fontSize = 28.sp)
                    }
                }
            }
            Column(Modifier.bringIntoViewRequester(categoriesRequester), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Категории слов", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Проверено переводом / всего слов", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val columns = if (maxWidth >= 300.dp && fontScale <= 1.25f) 2 else 1
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    catalog.categories.chunked(columns).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { category ->
                                val count = current?.let { snapshot ->
                                    catalog.entries.count { it.categoryId == category.id && it.id in snapshot.tested }
                                }
                                CategoryTile(category, count, dark, Modifier.weight(1f)) { onOpen(category.id) }
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgressPanel(total: Int, current: HomeProgress?, failed: Boolean, dark: Boolean,
                          onProgress: () -> Unit, onRetry: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    val primary = MaterialTheme.colorScheme.primary
    val tested = current?.tested?.size
    val fraction = if (tested != null && total > 0) tested.toFloat() / total else 0f
    Column(Modifier.fillMaxWidth()
        .shadow(8.dp, shape, clip = false, ambientColor = primary.copy(alpha = 0.30f), spotColor = primary.copy(alpha = 0.32f))
        .clip(shape)
        .background(referenceSurfaceBrush(primary))
        .border(1.dp, if (dark) Color(0xFF858689) else Color(0xFFE1EBFA), shape)
        .padding(if (dark) 10.dp else 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(47.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(12, 21, 29).forEach { h ->
                        Box(Modifier.width(6.dp).height(h.dp).background(primary, RoundedCornerShape(3.dp)))
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Текущий этап: ", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("Слова", color = primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                }
                Text(when {
                    failed -> "Не удалось прочитать историю"
                    tested == null -> "Загружаем историю…"
                    else -> "Проверено " + tested + " из " + total + " слов"
                }, color = primary, style = MaterialTheme.typography.bodyMedium)
                if (current != null) Text("Узнано дважды с интервалом: " + current.recognized.size + " из " + total, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (tested != null && !dark) Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(progress = { fraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxSize().padding(3.dp), color = primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant, strokeWidth = 5.dp)
                Text((fraction * 100).toInt().toString() + "%", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
            }
        }
        if (dark && tested != null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f).height(9.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
                if (fraction > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .clip(CircleShape).background(Brush.verticalGradient(listOf(Color(0xFFABF7FF), Color(0xFF00A8CD)))))
            }
            Text("$tested / $total", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
        }
        if (failed) TextButton(onClick = onRetry) { Text("Повторить") }
        else TextButton(onClick = onProgress, modifier = Modifier.align(Alignment.End)) { Text("Подробнее  ›") }
    }
}

@Composable
private fun CategoryTile(category: VocabularyCategory, tested: Int?, dark: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(19.dp)
    val source = Color(category.backgroundColor)
    val border = Color(category.borderColor)
    // Keep the approved category identity, but give bright colors depth.
    val top = if (dark) lerp(source, Color(0xFF28292B), 0.58f) else lerp(source, Color.White, 0.12f)
    val bottom = if (dark) lerp(border, Color(0xFF191A1C), 0.56f) else lerp(source, border, 0.33f)
    // White text requires contrast at both ends of the gradient.
    val whiteContrast = 1.05f / (maxOf(top.luminance(), bottom.luminance()) + 0.05f)
    val darkText = Color(0xFF071526)
    val darkContrast = (minOf(top.luminance(), bottom.luminance()) + 0.05f) / (darkText.luminance() + 0.05f)
    val useWhite = whiteContrast >= 4.5f
    val foreground = if (useWhite) Color.White else if (darkContrast >= 4.5f) darkText else Color.White
    val needsScrim = !useWhite && darkContrast < 4.5f
    val stops = if (needsScrim) listOf(lerp(top, Color.Black, 0.5f), lerp(bottom, Color.Black, 0.5f)) else listOf(top, bottom)
    Column(modifier.heightIn(min = 90.dp)
        .shadow(if (dark) 9.dp else 6.dp, shape, clip = false,
            ambientColor = if (dark) source.copy(alpha = 0.42f) else Color(0xFF6788AA).copy(alpha = 0.25f),
            spotColor = if (dark) source.copy(alpha = 0.55f) else Color(0xFF6788AA).copy(alpha = 0.30f))
        .clip(shape)
        .background(Brush.linearGradient(stops))
        .border(1.dp, if (dark) source.copy(alpha = 0.42f) else border.copy(alpha = 0.30f), shape)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Box(Modifier.size(31.dp).background(foreground.copy(alpha = 0.12f), RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                Icon(painterResource(categoryIcon(category.id)), null, tint = foreground, modifier = Modifier.size(23.dp))
            }
            Text(if (tested == null) "—/" + category.wordCount else tested.toString() + "/" + category.wordCount,
                color = foreground, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodySmall)
        }
        Text(categoryShortTitle(category), color = foreground, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
        if (tested != null && category.wordCount > 0) {
            Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(foreground.copy(alpha = 0.20f))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth((tested.toFloat() / category.wordCount).coerceIn(0f, 1f)).background(foreground.copy(alpha = 0.86f)))
            }
        }
    }
}

private fun categoryShortTitle(category: VocabularyCategory) = when (category.id) {
    "communication" -> "Общение"
    "relations" -> "Связь слов"
    "verbs_basic" -> "Основные действия"
    "verbs_daily" -> "Повседневные действия"
    "people_health" -> "Люди и здоровье"
    "home_objects" -> "Дом и предметы"
    "food_drink" -> "Еда и напитки"
    "city_work_services" -> "Город и услуги"
    "time_numbers" -> "Время и числа"
    "qualities_states" -> "Качества и состояния"
    else -> category.title
}

private fun categoryIcon(id: String): Int = when (id) {
    "communication" -> R.drawable.heb_cat_communication
    "relations" -> R.drawable.heb_cat_relations
    "verbs_basic" -> R.drawable.heb_cat_verbs_basic
    "verbs_daily" -> R.drawable.heb_cat_verbs_daily
    "people_health" -> R.drawable.heb_cat_people_health
    "home_objects" -> R.drawable.heb_cat_home_objects
    "food_drink" -> R.drawable.heb_cat_food_drink
    "city_work_services" -> R.drawable.heb_cat_city_work_services
    "time_numbers" -> R.drawable.heb_cat_time_numbers
    "qualities_states" -> R.drawable.heb_cat_qualities_states
    else -> R.drawable.ic_study
}
