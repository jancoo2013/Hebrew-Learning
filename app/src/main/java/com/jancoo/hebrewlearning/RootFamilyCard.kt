package com.jancoo.hebrewlearning

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jancoo.hebrewlearning.data.VocabularyEntry
import com.jancoo.hebrewlearning.data.VocabularyCategory
import kotlinx.serialization.json.*

private data class FamilyWord(val he: String, val ru: String, val pronunciation: String, val indices: Set<Int>, val niqqud: String?)
private data class FamilyCard(val root: String, val words: List<FamilyWord>, val phrase: String, val pronunciation: String, val translation: String)

private fun loadFamilies(text: String): Map<String, FamilyCard> {
    val records = Json.parseToJsonElement(text).jsonArray
    return records.associate { record ->
        val obj = record.jsonObject
        fun JsonObject.str(key: String) = getValue(key).jsonPrimitive.content
        val words = obj.getValue("words").jsonArray.map { item ->
            val w = item.jsonObject
            val he = w.str("he")
            val indices = w.getValue("indices").jsonArray.map { it.jsonPrimitive.int }.toSet()
            require(indices.all { it in he.indices })
            FamilyWord(he, w.str("ru"), w.str("pronunciation"), indices,
                (w["he_niqqud"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() })
        }
        require(words.size in 1..4)
        val phrase = obj.getValue("phrase").jsonObject
        obj.str("anchor_id") to FamilyCard(obj.str("root"), words, phrase.str("he"), phrase.str("pronunciation_ru"), phrase.str("ru"))
    }.also { require(it.size == 116) }
}

@Composable
internal fun LearningWordCard(entry: VocabularyEntry, category: VocabularyCategory, revealed: Boolean) {
    val context = LocalContext.current.applicationContext
    val families = remember(context) {
        runCatching { context.assets.open("root-card-presentation.json").bufferedReader(Charsets.UTF_8).use { loadFamilies(it.readText()) } }
            .getOrElse { android.util.Log.e("RootCards", "Family catalog unavailable", it); emptyMap() }
    }
    val family = families[entry.id]
    if (family == null || !revealed) {
        WordCard(entry, category, revealed)
        return
    }
    val gold = Color(0xFFFFD28A)
    val edge = Color(category.borderColor)
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().testTag("root-family-card").referenceGlow(edge, 24.dp, .65f)
        .clip(shape).background(Brush.verticalGradient(listOf(lerp(Color(0xFF172331), edge, .20f), Color(0xFF101923))))
        .border(1.5.dp, gold, shape).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text(category.title, color = gold, style = MaterialTheme.typography.labelMedium)
        cardReferences[entry.id]?.let { ref ->
            Image(painterResource(ref.image), null, Modifier.fillMaxWidth().heightIn(max = 200.dp)
                .aspectRatio(540f / 255f).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Fit)
        }
        HebrewText(family.root, Modifier.fillMaxWidth(), 20, gold)
        family.words.forEachIndexed { index, word ->
            if (index > 0) HorizontalDivider(color = gold.copy(alpha = .25f))
            val marked = buildAnnotatedString {
                word.he.forEachIndexed { i, ch ->
                    withStyle(SpanStyle(color = if (i in word.indices) gold else Color(0xFFF4F1EA),
                        fontWeight = if (i in word.indices) FontWeight.Bold else FontWeight.Normal)) { append(ch) }
                }
            }
            Text(marked, Modifier.fillMaxWidth(), fontSize = (if (index == 0) 38 else 27).sp,
                textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Rtl))
            // Keep editorial root indices on unpointed spelling; niqqud can change the letter count.
            word.niqqud?.let { pointed ->
                HebrewText(pointed, Modifier.fillMaxWidth(), if (index == 0) 26 else 21, Color(0xFFD9DDE3))
            }
            Text(word.pronunciation, color = Color(0xFFD9DDE3), textAlign = TextAlign.Center)
            Text(word.ru, color = Color(0xFFF4F1EA), textAlign = TextAlign.Center,
                style = if (index == 0) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge)
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF263545)).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            HebrewText(family.phrase, Modifier.fillMaxWidth(), 23, gold)
            Text(family.pronunciation, color = Color(0xFFD9DDE3), textAlign = TextAlign.Center)
            Text(family.translation, color = Color(0xFFF4F1EA), textAlign = TextAlign.Center)
        }
    }
}
