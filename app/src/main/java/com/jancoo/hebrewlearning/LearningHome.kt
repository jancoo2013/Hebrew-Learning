package com.jancoo.hebrewlearning

import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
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
internal fun LearningHome(catalog: Catalog, onOpen: (String) -> Unit, onSettings: () -> Unit, onPersonal: () -> Unit = {}) {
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
            if (manualError) UiText("Не удалось сохранить сложность. Попробуй ещё раз.", color = MaterialTheme.colorScheme.error)
            JourneyScene(onWords = onPersonal, startEnabled = current != null)
            TextButton(onClick = { scope.launch { categoriesRequester.bringIntoView() } }, modifier = Modifier.fillMaxWidth()) {
                UiText("Самостоятельное обучение по категориям")
            }
            if (progress?.isFailure == true) TextButton(onClick = { retry++ }) {
                UiText("Не удалось загрузить прогресс. Повторить")
            }
            current?.resume?.let { lesson ->
                Surface(
                    onClick = { onOpen(lesson.category.id) },
                    shape = RoundedCornerShape(panelCorner),
                    color = sandstoneSurface(dark),
                    border = BorderStroke(1.dp, sandstoneBorder(dark)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(painterResource(categoryIcon(lesson.category.id)), null, tint = sandstoneAccent(dark), modifier = Modifier.size(30.dp))
                        Column(Modifier.weight(1f)) {
                            UiText("Продолжить занятие по категории", fontWeight = FontWeight.Normal)
                            UiText(lesson.category.title + " · " + lesson.completed + "/" + lesson.total, style = MaterialTheme.typography.bodySmall)
                        }
                        UiText("›", color = sandstoneAccent(dark), fontSize = 28.sp)
                    }
                }
            }
            Column(Modifier.bringIntoViewRequester(categoriesRequester), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                UiText("Категории слов", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Normal)
                UiText("Проверено переводом / всего слов", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
private fun CategoryTile(category: VocabularyCategory, tested: Int?, dark: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val source = Color(category.backgroundColor)
    val backing = lerp(source, Color(0xFF597885), .20f)
    LayeredPanel(modifier, backing = backing, depth = 6.dp,
        frontModifier = Modifier.clickable(role = Role.Button, onClick = onClick)) {
        Column(Modifier.fillMaxWidth().heightIn(min = 86.dp).padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(if (tested == null) "—/" + category.wordCount else tested.toString() + "/" + category.wordCount,
                color = layerInk, fontSize = 17.sp, fontWeight = FontWeight.Normal)
            Text(categoryShortTitle(category), color = Color(0xFF344953), fontWeight = FontWeight.Normal,
                style = MaterialTheme.typography.titleSmall)
            if (tested != null && category.wordCount > 0) {
                Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Color(0xFFAEBAC0))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth((tested.toFloat() / category.wordCount).coerceIn(0f, 1f))
                        .background(layerBlueBack))
                }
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
