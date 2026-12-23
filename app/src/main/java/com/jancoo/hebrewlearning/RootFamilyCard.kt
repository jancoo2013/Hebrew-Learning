package com.jancoo.hebrewlearning

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.jancoo.hebrewlearning.data.VocabularyCategory
import com.jancoo.hebrewlearning.data.VocabularyEntry
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal data class LearningCardWord(
    val id: String,
    val hebrew: String,
    val pronunciation: String,
    val translation: String,
    // Logical zero-based UTF-16 offsets in unpointed Hebrew. Hebrew letters occupy one code unit.
    val rootIndices: List<Int> = emptyList(),
) {
    companion object {
        fun from(entry: VocabularyEntry) =
            LearningCardWord(entry.id, entry.hebrew, entry.pronunciation, entry.translation)
    }
}

internal data class LearningCardFamily(
    val root: String,
    val anchor: LearningCardWord,
    val primary: List<LearningCardWord>,
) {
    fun visiblePrimary(visibleIds: Set<String>?): List<LearningCardWord> =
        if (visibleIds == null) primary else primary.filter { it.id in visibleIds }

    /** Relatives provide context, not independent study targets. New forms come first. */
    fun studyPrimary(extras: List<LearningCardWord>, studiedIds: Set<String>): List<LearningCardWord> =
        (primary + extras).filter { it.id != anchor.id && it.hebrew != anchor.hebrew }
            .distinctBy { it.hebrew }.sortedBy { it.id in studiedIds }.take(3)
}

private fun Char.radical(): Char = when (this) {
    'ך' -> 'כ'
    'ם' -> 'מ'
    'ן' -> 'נ'
    'ף' -> 'פ'
    'ץ' -> 'צ'
    else -> this
}

/** Validates supplied positions as an ordered subset of the radicals, allowing absent weak radicals. */
internal fun validRootIndices(hebrew: String, root: String, indices: List<Int>): Boolean {
    if (indices.zipWithNext().any { (a, b) -> a >= b }) return false
    val radicals = root.filter { it in 'א'..'ת' }.map { it.radical() }.iterator()
    return indices.all { index ->
        val letter = hebrew.getOrNull(index)?.takeIf { it in 'א'..'ת' }?.radical()
        letter != null && radicals.asSequence().any { it == letter }
    }
}

internal fun loadLearningCardFamilies(text: String): Map<String, LearningCardFamily> = buildMap {
    for (record in Json.parseToJsonElement(text).jsonArray) {
        val obj = record.jsonObject
        fun JsonObject.string(key: String) = getValue(key).jsonPrimitive.content
        val anchorId = obj.string("anchor_id")
        val root = obj.string("root")
        val words = obj.getValue("words").jsonArray.map { item ->
            val word = item.jsonObject
            val id = word.string("id")
            val hebrew = word.string("he")
            val indices = word.getValue("indices").jsonArray.map { it.jsonPrimitive.int }
            val verifiedIndices = if (validRootIndices(hebrew, root, indices)) indices else {
                Log.w("LearningCards", "Invalid stored root positions for $anchorId/$id")
                emptyList()
            }
            LearningCardWord(id, hebrew, word.string("pronunciation"), word.string("ru"), verifiedIndices)
        }
        require(words.size in 1..4 && words.first().id == anchorId && words.distinctBy { it.id }.size == words.size)
        require(put(anchorId, LearningCardFamily(root, words.first(), words.drop(1))) == null)
    }
    require(size == 116)
}

/** Supplementary words and inflected forms are presentation-only, not new dictionary
 * entries or quiz targets. The original validated curriculum stays unchanged. */
internal fun loadStudyFamilyExtras(text: String, families: Map<String, LearningCardFamily>): Map<String, List<LearningCardWord>> =
    Json.parseToJsonElement(text).jsonObject.mapValues { (id, raw) ->
        val family = families.getValue(id)
        raw.jsonArray.map { item ->
            val word = item.jsonObject
            fun string(key: String) = word.getValue(key).jsonPrimitive.content
            val hebrew = string("he")
            val indices = word.getValue("indices").jsonArray.map { it.jsonPrimitive.int }
            require(validRootIndices(hebrew, family.root, indices))
            LearningCardWord(string("id"), hebrew, string("pronunciation"), string("ru"), indices)
        }
    }

internal fun findStudyFamily(entry: VocabularyEntry, families: Map<String, LearningCardFamily>,
                              extras: Map<String, List<LearningCardWord>>): LearningCardFamily? {
    families[entry.id]?.let { return it }
    // A standalone noun/adjective can display an explicitly related verb and other
    // members of the same audited family. Don't infer a family just from spelling.
    val matches = families.values.filter { f -> (f.primary + extras[f.anchor.id].orEmpty()).any { it.id == entry.id } }
    if (matches.map { it.root }.distinct().size != 1) return null
    val members = matches.flatMap { f -> listOf(f.anchor) + f.primary + extras[f.anchor.id].orEmpty() }
        .distinctBy { it.id }
    val anchor = members.firstOrNull { it.id == entry.id } ?: return null
    return LearningCardFamily(matches.first().root, anchor, members.filter { it.id != entry.id })
}

@Composable
internal fun LearningWordCard(
    entry: VocabularyEntry,
    category: VocabularyCategory,
    revealed: Boolean,
    visibleIds: Set<String>? = null,
    studyContext: Set<String>? = null,
) {
    val context = LocalContext.current.applicationContext
    val families = remember(context) {
        // This packaged snapshot already contains the audited primary members and logical offsets.
        runCatching {
            context.assets.open("root-card-presentation.json").bufferedReader(Charsets.UTF_8)
                .use { loadLearningCardFamilies(it.readText()) }
        }.getOrElse {
            Log.e("LearningCards", "Family catalog unavailable", it)
            emptyMap()
        }
    }
    val extras = remember(context, families) {
        runCatching {
            context.assets.open("root-card-study-extras.json").bufferedReader(Charsets.UTF_8)
                .use { loadStudyFamilyExtras(it.readText(), families) }
        }.getOrElse {
            Log.e("LearningCards", "Study family supplements unavailable", it)
            emptyMap()
        }
    }
    val family = (if (studyContext != null) findStudyFamily(entry, families, extras) else families[entry.id])?.takeIf { revealed }
    LearningCard(
        category, family?.anchor ?: LearningCardWord.from(entry), revealed,
        primary = if (studyContext != null) family?.studyPrimary(extras[entry.id].orEmpty(), studyContext).orEmpty()
            else family?.visiblePrimary(visibleIds).orEmpty(), family = family != null,
    )
}
