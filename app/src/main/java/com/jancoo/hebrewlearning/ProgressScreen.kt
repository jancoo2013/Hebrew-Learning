package com.jancoo.hebrewlearning

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.jancoo.hebrewlearning.adaptive.ProgressOverview
import com.jancoo.hebrewlearning.adaptive.ProgressStore
import com.jancoo.hebrewlearning.adaptive.SharedDifficultyStore
import com.jancoo.hebrewlearning.data.Catalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun ProgressSection(catalog: Catalog, dictionaryOpen: Boolean, dictionaryId: String?,
                             onDictionary: () -> Unit, onWord: (String) -> Unit) {
    val context = LocalContext.current
    val selfAssessment = context.getSharedPreferences("heb_ui", android.content.Context.MODE_PRIVATE)
        .getInt("placement_level", 0).takeIf { it in 1..4 }
    var retry by remember { mutableIntStateOf(0) }
    val saved = rememberSaveableStateHolder()
    val result by produceState<Result<Pair<ProgressOverview, Int>>?>(null, catalog, retry) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val prefs = context.getSharedPreferences("heb_ui", android.content.Context.MODE_PRIVATE)
                val ids = catalog.entries.map { it.id }.toSet()
                val learned = prefs.getString(COURSE_PREF, null)?.let(CourseCodec::decode)?.learned.orEmpty()
                val viewed = ids.filter { prefs.getLong("viewed_" + it, -1L) >= 0L }.toSet() + learned.filter { it in ids }
                val history = ProgressStore(context.applicationContext).read()
                ProgressOverview.from(ids, viewed, history) to
                    SharedDifficultyStore(context.applicationContext).load(catalog.difficultyBands, history).band
            }
        }
    }
    val snapshot = result?.getOrNull()
    if (snapshot == null) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (result?.isFailure == true) DesignPanel {
                UiText("Не удалось прочитать историю. Данные не сброшены.")
                ReferenceButton(onClick = { retry++ }) { UiText("Повторить") }
            } else {
                CircularProgressIndicator()
                UiText("Загружаем прогресс…")
            }
        }
        return
    }
    val (overview, band) = snapshot
    if (dictionaryOpen) {
        val entry = catalog.entries.firstOrNull { it.id == dictionaryId }
        val category = catalog.categories.firstOrNull { it.id == entry?.categoryId }
        if (entry != null && category != null) DictionaryDetail(entry, category)
        else saved.SaveableStateProvider("progress_dictionary") {
            DictionaryList(catalog, overview.learnedWords, onWord)
        }
        return
    }
    val total = catalog.entries.size
    val ratio = if (total == 0) 0f else overview.tested.size.toFloat() / total
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        UiText("Мой прогресс", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Normal)
        ReferenceProgressRoute(onDictionary)
        DesignPanel {
            UiText("Статистика", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Normal)
            UiText("Текущий этап: Слова", fontWeight = FontWeight.Normal)
            UiText("Самооценка: " + (selfAssessment?.let { AdaptivePlacement.labels[it] } ?: "не указана"),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            UiText("Текущая сложность: " + courseLevelForBand(band) + " из 3", color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Normal)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(86.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(progress = { ratio.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxSize(),
                        strokeWidth = 8.dp, trackColor = MaterialTheme.colorScheme.surfaceVariant)
                    UiText((ratio * 100).toInt().toString() + "%", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Normal)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    UiText("Проверено переводом", fontWeight = FontWeight.Normal)
                    UiText("${overview.tested.size} из $total слов", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                    UiText("Это охват проверки, не процент знания.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        DesignPanel {
            UiText("История обучения", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Normal)
            ProgressMetric("Просмотрено в обучении", overview.viewed.size)
            ProgressMetric("Узнано дважды с интервалом", overview.confirmed.size)
            ProgressMetric("Слов с совпадением устного ответа", overview.spokenMatches.size)
            ProgressMetric("Всего сохранённых ответов", overview.answers)
            UiText("Распознавание речи не подтверждает качество произношения.", style = MaterialTheme.typography.bodySmall)
        }
        DesignPanel {
            UiText("Изученные слова", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Normal)
            UiText("${overview.learnedWords.size} слов: просмотренные в обучении и когда-либо подтверждённо знакомые по переводу.")
            ReferenceButton(onClick = onDictionary, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                UiText("Открыть словарь  ›")
            }
        }
        DesignPanel {
            UiText("По категориям", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Normal)
            UiText("Проверено переводом / всего", style = MaterialTheme.typography.bodySmall)
            catalog.categories.forEach { category ->
                val ids = catalog.entries.filter { it.categoryId == category.id }.map { it.id }.toSet()
                val count = ids.count { it in overview.tested }
                val coverage = if (ids.isEmpty()) 0f else count.toFloat() / ids.size
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UiText(category.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    UiText("$count/${ids.size}", fontWeight = FontWeight.Normal)
                }
                Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(5.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)) {
                    Box(Modifier.fillMaxWidth(coverage.coerceIn(0f, 1f)).fillMaxHeight()
                        .background(Color(category.borderColor)))
                }
            }
        }
    }
}

@Composable
private fun ProgressMetric(label: String, value: Int) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        UiText(label, Modifier.weight(1f))
        UiText(value.toString(), color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Normal, style = MaterialTheme.typography.titleLarge)
    }
}
