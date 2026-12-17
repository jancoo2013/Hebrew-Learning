package com.jancoo.hebrewlearning.data

import java.io.IOException
import com.jancoo.hebrewlearning.RootRuntime
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.CharacterCodingException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

data class VocabularyEntry(
    val id: String,
    val categoryId: String,
    val hebrew: String,
    val pronunciation: String,
    val translation: String,
    val hebrewWithNiqqud: String?,
    val validatedSpokenAnswers: Set<String> = emptySet(),
)

data class VocabularyCategory(
    val id: String,
    val title: String,
    val backgroundColor: Int,
    val borderColor: Int,
    val wordCount: Int,
)

data class Catalog(
    val categories: List<VocabularyCategory>,
    val entries: List<VocabularyEntry>,
    val difficultyBands: Map<String, Int> = emptyMap(),
    val rootBankJson: String? = null,
    val rootFamiliesJson: String? = null,
) {
    internal val rootRuntime: RootRuntime? by lazy {
        rootBankJson?.let { RootRuntime.parse(it, requireNotNull(rootFamiliesJson), entries, difficultyBands) }
    }
}

sealed interface CatalogState {
    data object Loading : CatalogState
    data object Unavailable : CatalogState
    data object Invalid : CatalogState
    data class Ready(val catalog: Catalog) : CatalogState
}

class CatalogRepository(private val openAsset: (String) -> InputStream, private val expanded: Boolean) {
    constructor(openAsset: (String) -> InputStream) : this(openAsset, false)
    fun load(): CatalogState = try {
        val vocabulary = readObject(if (expanded) "hebrew-core-root-expanded.json" else "hebrew-core-500.json")
        val palette = readObject("card-style.json").requiredObject("palette")
        val catalog = parseCatalog(vocabulary, palette)
        val active = if (expanded) catalog.copy(
            rootBankJson = readText("hebrew-recognition-bank-680.json"),
            rootFamiliesJson = readText("hebrew-root-cards.json"),
        ).also { requireNotNull(it.rootRuntime) } else catalog
        CatalogState.Ready(active)
    } catch (_: CharacterCodingException) {
        CatalogState.Invalid
    } catch (_: IOException) {
        CatalogState.Unavailable
    } catch (_: IllegalArgumentException) {
        CatalogState.Invalid
    }

    private fun readText(fileName: String): String =
        InputStreamReader(openAsset(fileName), Charsets.UTF_8.newDecoder()).use { it.readText() }

    private fun readObject(fileName: String): JsonObject =
        requireNotNull(Json.parseToJsonElement(readText(fileName)) as? JsonObject)

    private fun loadDifficulty(entryIds: Set<String>): Map<String, Int> = try {
        val metadata = readObject(if (expanded) "hebrew-root-difficulty-676.json" else "hebrew-word-difficulty-500.json")
        require(metadata["schema_version"] == JsonPrimitive(1))
        require(metadata.requiredText("language") == "he")
        val records = requireNotNull(metadata["entries"] as? JsonArray)
        val bands = buildMap {
            for (record in records) {
                val entry = requireNotNull(record as? JsonObject)
                val id = entry.requiredText("id")
                val value = requireNotNull(entry["band"] as? JsonPrimitive)
                val band = requireNotNull(value.intOrNull)
                require(!value.isString && band in 1..6 && put(id, band) == null)
            }
        }
        require(bands.keys == entryIds)
        bands
    } catch (_: IOException) {
        emptyMap()
    } catch (_: IllegalArgumentException) {
        emptyMap()
    }

    private fun parseCatalog(vocabulary: JsonObject, palette: JsonObject): Catalog {
        val categoryNames = vocabulary.requiredObject("categories")
        require(categoryNames.isNotEmpty() && categoryNames.keys == palette.keys)

        val records = requireNotNull(vocabulary["entries"] as? JsonArray)
        val declaredCount = requireNotNull(vocabulary["entry_count"] as? JsonPrimitive)
        require(records.isNotEmpty() && !declaredCount.isString && records.size == declaredCount.intOrNull)

        val entryIds = HashSet<String>()
        val entries = records.map { record ->
            val entry = requireNotNull(record as? JsonObject)
            val id = entry.requiredText("id")
            val categoryId = entry.requiredText("category")
            require(entryIds.add(id) && categoryId in categoryNames)

            VocabularyEntry(
                id = id,
                categoryId = categoryId,
                hebrew = entry.requiredText("he"),
                pronunciation = entry.requiredText("pronunciation_ru"),
                translation = entry.requiredText("ru"),
                hebrewWithNiqqud = entry.optionalText("he_niqqud"),
                validatedSpokenAnswers = entry.optionalTextSet("validated_spoken_answers"),
            )
        }
        val counts = entries.groupingBy(VocabularyEntry::categoryId).eachCount()
        val categories = categoryNames.keys.map { id ->
            val colors = palette.requiredObject(id)
            VocabularyCategory(
                id = id,
                title = categoryNames.requiredText(id),
                backgroundColor = colors.requiredColor("background"),
                borderColor = colors.requiredColor("border"),
                wordCount = counts[id] ?: 0,
            )
        }
        return Catalog(categories, entries, loadDifficulty(entryIds))
    }
}

private val rgbHexColor = Regex("#[0-9a-fA-F]{6}")

private fun JsonObject.requiredObject(key: String): JsonObject =
    requireNotNull(this[key] as? JsonObject)

private fun JsonObject.optionalText(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }

private fun JsonObject.optionalTextSet(key: String): Set<String> {
    val value = this[key]
    if (value == null || value == JsonNull) return emptySet()
    return requireNotNull(value as? JsonArray).mapTo(mutableSetOf()) { element ->
        val text = requireNotNull(element as? JsonPrimitive)
        require(text.isString && text.content.isNotBlank())
        text.content
    }
}

private fun JsonObject.requiredText(key: String): String = requireNotNull(optionalText(key))

private fun JsonObject.requiredColor(key: String): Int {
    val hex = requiredText(key)
    require(rgbHexColor.matches(hex))
    return hex.substring(1).toInt(radix = 16) or 0xFF000000.toInt()
}
