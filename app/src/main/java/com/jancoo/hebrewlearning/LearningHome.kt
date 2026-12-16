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
private data class HomeProgress(val tested: Set<String>, val recognized: Set<String>, val resume: ResumeLesson?, val band: Int)

@Composable
internal fun LearningHome(catalog: Catalog, onOpen: (String) -> Unit, onProgress: () -> Unit, onSettings: () -> Unit) {
    val context = LocalContext.current
    var retry by remember { mutableIntStateOf(0) }
    val progress by produceState<Result<HomeProgress>?>(null, catalog, retry) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val prefs = context.getSharedPreferences("heb_ui", android.content.Context.MODE_PRIVATE)
                val history = ProgressStore(context.applicationContext).read()
                val valid = catalog.entries.map { it.id }.toSet()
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
                HomeProgress(tested, recognized, resume, band)
            }
        }
    }
    val current = progress?.getOrNull()
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.2f
    val fontScale = LocalDensity.current.fontScale
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        JerusalemHeader(dark, onSettings)
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ProgressPanel(catalog.entries.size, current, progress?.isFailure == true, dark, onProgress) { retry++ }
            current?.let { snapshot ->
                Text("Текущая сложность: " + snapshot.band + " из 6", color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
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
                            Text("Продолжить занятие", fontWeight = FontWeight.Bold)
                            Text(lesson.category.title + " · " + lesson.completed + "/" + lesson.total, style = MaterialTheme.typography.bodySmall)
                        }
                        Text("›", color = MaterialTheme.colorScheme.primary, fontSize = 28.sp)
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
private fun JerusalemHeader(dark: Boolean, onSettings: () -> Unit) {
    val shape = RoundedCornerShape(bottomStart = 27.dp, bottomEnd = 27.dp)
    Box(Modifier.fillMaxWidth().heightIn(min = 192.dp).shadow(9.dp, shape, clip = false,
        ambientColor = Color(0xFF2165D4), spotColor = Color(0xFF2165D4)).clip(shape)) {
        Image(painterResource(R.drawable.heb_jerusalem_hero), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            if (dark) listOf(Color(0xE0081937), Color(0x5510203C), Color(0x2210203C))
            else listOf(Color(0xDF0C438C), Color(0x5C145B9C), Color.Transparent)
        )))
        Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 78.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(44.dp).background(Color.White, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                    Text("א", color = Color(0xFF2165D4), fontSize = 29.sp, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f)) {
                    Text("Hebrew Learning", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Изучай иврит шаг за шагом", color = Color(0xFFE7F3FF), style = MaterialTheme.typography.bodyMedium)
                }
                IconButton(onClick = onSettings) {
                    Icon(painterResource(R.drawable.ic_settings), "Настройки", tint = Color.White, modifier = Modifier.size(25.dp))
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
        .background(MaterialTheme.colorScheme.surface)
        .border(1.dp, if (dark) primary.copy(alpha = 0.20f) else Color(0xFFE1EBFA), shape)
        .padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(47.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(12, 21, 29).forEach { h ->
                        Box(Modifier.width(6.dp).height(h.dp).background(primary, RoundedCornerShape(3.dp)))
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                Text("Мой прогресс", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text(when {
                    failed -> "Не удалось прочитать историю"
                    tested == null -> "Загружаем историю…"
                    else -> "Проверено " + tested + " из " + total + " слов"
                }, color = primary, style = MaterialTheme.typography.bodyMedium)
                if (current != null) Text("Узнано дважды с интервалом: " + current.recognized.size, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (tested != null) Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(progress = { fraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxSize().padding(3.dp), color = primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant, strokeWidth = 5.dp)
                Text((fraction * 100).toInt().toString() + "%", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
            }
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
    val top = if (dark) lerp(source, Color(0xFF17283F), 0.55f) else lerp(source, Color.White, 0.12f)
    val bottom = if (dark) lerp(border, Color(0xFF0B1423), 0.48f) else lerp(source, border, 0.33f)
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
