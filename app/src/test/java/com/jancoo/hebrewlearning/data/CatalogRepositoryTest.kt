package com.jancoo.hebrewlearning.data

import java.io.File
import java.io.FileNotFoundException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogRepositoryTest {
    private val assets = File(checkNotNull(System.getProperty("catalogAssetsDir")))
    private val vocabulary by lazy {
        Json.parseToJsonElement(File(assets, "hebrew-core-500.json").readText()).jsonObject
    }
    private val palette by lazy {
        Json.parseToJsonElement(File(assets, "card-style.json").readText()).jsonObject
    }

    @Test
    fun loadsAll524Entries() {
        assertEquals(524, loadCatalog().entries.size)
    }

    @Test
    fun keepsExactlyTheOriginalIdsEvenWhenEntriesAreReordered() {
        val ids = loadCatalog().entries.map(VocabularyEntry::id)
        val expectedIds = (1..524).map { "he-" + it.toString().padStart(3, '0') }
        assertEquals(expectedIds.toSet(), ids.toSet())
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(ids.reversed(), loadCatalog(entriesChanged { it.reversed() }).entries.map { it.id })
    }

    @Test
    fun usesVocabularyCategoryMappingAndCounts() {
        val catalog = loadCatalog()
        assertEquals(
            mapOf(
                "communication" to "Общение, местоимения и вопросы",
                "relations" to "Связь слов, предлоги и наречия",
                "verbs_basic" to "Основные действия",
                "verbs_daily" to "Повседневные действия",
                "people_health" to "Люди, тело и здоровье",
                "home_objects" to "Дом и предметы",
                "food_drink" to "Еда и напитки",
                "city_work_services" to "Город, работа, услуги и общение",
                "time_numbers" to "Время и числа",
                "qualities_states" to "Качества и состояния",
            ),
            catalog.categories.associate { it.id to it.title },
        )
        assertEquals(mapOf(
                "home_objects" to 41,
                "food_drink" to 40,
                "verbs_basic" to 66,
                "communication" to 37,
                "relations" to 51,
                "verbs_daily" to 50,
                "people_health" to 50,
                "city_work_services" to 100,
                "time_numbers" to 35,
                "qualities_states" to 54
            ), catalog.categories.associate { it.id to it.wordCount })
        val expectedMapping = vocabulary.getValue("entries").jsonArray.associate { record ->
            val entry = record.jsonObject
            entry.getValue("id").jsonPrimitive.content to entry.getValue("category").jsonPrimitive.content
        }
        assertEquals(expectedMapping, catalog.entries.associate { it.id to it.categoryId })

        val movedEntry = firstEntryChanged("category" to JsonPrimitive("food_drink"))
        val counts = loadCatalog(movedEntry).categories.associate { it.id to it.wordCount }
        assertEquals(40, counts.getValue("home_objects"))
        assertEquals(41, counts.getValue("food_drink"))
    }

    @Test
    fun loadsAllApprovedBackgroundAndBorderColors() {
        val expected = mapOf(
            "communication" to (0xFFFFFFFF.toInt() to 0xFFB4BDC5.toInt()),
            "relations" to (0xFFD0D3D6.toInt() to 0xFF858B91.toInt()),
            "verbs_basic" to (0xFFF54747.toInt() to 0xFFBC2525.toInt()),
            "verbs_daily" to (0xFFFFE02B.toInt() to 0xFFCFAD00.toInt()),
            "people_health" to (0xFF35CE79.toInt() to 0xFF168C49.toInt()),
            "home_objects" to (0xFFB5E83D.toInt() to 0xFF80AC19.toInt()),
            "food_drink" to (0xFF40DDD5.toInt() to 0xFF00A6A6.toInt()),
            "city_work_services" to (0xFF3978ED.toInt() to 0xFF2054B5.toInt()),
            "time_numbers" to (0xFF63C9FF.toInt() to 0xFF2396CF.toInt()),
            "qualities_states" to (0xFF269E3B.toInt() to 0xFF176924.toInt()),
        )
        assertEquals(expected, loadCatalog().categories.associate { it.id to (it.backgroundColor to it.borderColor) })
    }

    @Test
    fun preservesHebrewNiqqudAndRussianStress() {
        val pointed = "בַּיִת"
        val word = loadCatalog(firstEntryChanged("he_niqqud" to JsonPrimitive(pointed)))
            .entries.single { it.id == "he-001" }
        assertEquals("בית", word.hebrew)
        assertEquals(pointed, word.hebrewWithNiqqud)
        assertEquals("ба\u0301йит", word.pronunciation)
    }

    @Test
    fun acceptsAdditionalOptionalVocabularyFields() {
        val additionalFields = Json.parseToJsonElement(
            """
            {
              "he_niqqud": null,
              "en": "house",
              "translations": {"ar": "بيت"},
              "grammar": "n:m",
              "forms": [{"he": "בתים"}],
              "example": {"he": "בית גדול", "ru": "большой дом"},
              "image": "images/he-001.webp",
              "audio": {"file": "audio/he-001.ogg"}
            }
            """.trimIndent(),
        ).jsonObject
        val extended = entriesChanged { listOf(JsonObject(it.first().jsonObject + additionalFields)) + it.drop(1) }
        val futureVersion = JsonObject(extended + ("schema_version" to JsonPrimitive(2)))
        assertEquals(loadCatalog(), loadCatalog(futureVersion))
    }

    @Test
    fun readsOnlyExplicitlyValidatedSpokenAnswers() {
        val extended = firstEntryChanged(
            "validated_spoken_answers" to JsonArray(listOf(JsonPrimitive("מִשְׁכָּן"))),
        )
        assertEquals(emptySet<String>(), loadCatalog().entries.first().validatedSpokenAnswers)
        assertEquals(setOf("מִשְׁכָּן"), loadCatalog(extended).entries.first().validatedSpokenAnswers)
        val malformed = firstEntryChanged("validated_spoken_answers" to JsonPrimitive("משכן"))
        assertEquals(CatalogState.Invalid, repository(malformed).load())
    }

    @Test
    fun missingVocabularyOrPaletteIsUnavailable() {
        for (missing in listOf("hebrew-core-500.json", "card-style.json")) {
            val result = CatalogRepository { name ->
                if (name == missing) throw FileNotFoundException(name)
                File(assets, name).inputStream()
            }.load()
            assertEquals(CatalogState.Unavailable, result)
        }
    }

    @Test
    fun malformedJsonAndInvalidUtf8AreInvalid() {
        for (malformed in listOf("{".toByteArray(), byteArrayOf(0xC3.toByte(), 0x28))) {
            val result = CatalogRepository { name ->
                if (name == "hebrew-core-500.json") malformed.inputStream()
                else File(assets, name).inputStream()
            }.load()
            assertEquals(CatalogState.Invalid, result)
        }
    }

    @Test
    fun rejectsInvalidVocabularyData() {
        val cases = listOf(
            firstEntryChanged("id" to JsonPrimitive("he-002")),
            firstEntryChanged("category" to JsonPrimitive("unknown_category")),
            firstEntryChanged("he" to JsonNull),
            firstEntryChanged("pronunciation_ru" to JsonPrimitive(123)),
            JsonObject(vocabulary + ("entry_count" to JsonPrimitive(499))),
        )
        for (case in cases) assertEquals(CatalogState.Invalid, repository(case).load())
    }

    @Test
    fun rejectsIncompletePaletteAndInvalidColor() {
        val colors = palette.getValue("palette").jsonObject
        val incomplete = JsonObject(palette + ("palette" to JsonObject(colors - "communication")))
        val communication = colors.getValue("communication").jsonObject
        val invalidColor = JsonObject(communication + ("background" to JsonPrimitive("#FFF")))
        val malformedColors = JsonObject(colors + ("communication" to invalidColor))
        val malformed = JsonObject(palette + ("palette" to malformedColors))
        assertEquals(CatalogState.Invalid, repository(paletteData = incomplete).load())
        assertEquals(CatalogState.Invalid, repository(paletteData = malformed).load())
    }

    @Test
    fun difficultyCoversEveryStableIdExactlyOnceWithValidBands() {
        val catalog = loadCatalog()
        assertEquals(524, catalog.difficultyBands.size)
        assertEquals(catalog.entries.map { it.id }.toSet(), catalog.difficultyBands.keys)
        assertEquals((1..6).toSet(), catalog.difficultyBands.values.toSet())
        for (category in catalog.entries.groupBy { it.categoryId }.values) {
            assertTrue(category.map { catalog.difficultyBands.getValue(it.id) }.distinct().size > 1)
        }
    }

    @Test
    fun loadsDifficultyIndependentlyOfVocabularyOrderCategoryAndRecordOrder() {
        val changed = entriesChanged { entries ->
            (listOf(JsonObject(entries.first().jsonObject + ("category" to JsonPrimitive("food_drink")))) +
                entries.drop(1)).reversed()
        }
        val metadata = File(assets, "hebrew-word-difficulty-500.json").readText()
        val reordered = difficultyChanged(metadata) { it.reversed() }
        val actual = (repository(changed, difficultyData = reordered).load() as CatalogState.Ready).catalog
        assertEquals(loadCatalog().difficultyBands, actual.difficultyBands)
    }

    @Test
    fun missingOrMalformedDifficultyPreservesTheCatalog() {
        val metadata = File(assets, "hebrew-word-difficulty-500.json").readText()
        val invalidRecords = listOf(
            difficultyChanged(metadata) { it.drop(1) },
            difficultyChanged(metadata) { listOf(it[1]) + it.drop(1) },
            difficultyChanged(metadata) { listOf(JsonObject(it.first().jsonObject + ("id" to JsonPrimitive("he-999")))) + it.drop(1) },
            difficultyChanged(metadata) { listOf(JsonObject(it.first().jsonObject + ("band" to JsonPrimitive(7)))) + it.drop(1) },
            difficultyChanged(metadata) { listOf(JsonObject(it.first().jsonObject + ("band" to JsonPrimitive("1")))) + it.drop(1) },
        )
        val expected = loadCatalog().copy(difficultyBands = emptyMap())
        for (invalid in invalidRecords + "{") {
            assertEquals(CatalogState.Ready(expected), repository(difficultyData = invalid).load())
        }
        val missing = CatalogRepository { name ->
            if (name == "hebrew-word-difficulty-500.json") throw FileNotFoundException(name)
            File(assets, name).inputStream()
        }
        assertEquals(CatalogState.Ready(expected), missing.load())
    }

    private fun difficultyChanged(text: String, transform: (JsonArray) -> List<JsonElement>): String {
        val root = Json.parseToJsonElement(text).jsonObject
        return JsonObject(root + ("entries" to JsonArray(transform(root.getValue("entries").jsonArray)))).toString()
    }

    private fun loadCatalog(vocabularyData: JsonObject? = null): Catalog =
        (repository(vocabularyData).load() as CatalogState.Ready).catalog

    private fun repository(
        vocabularyData: JsonObject? = null,
        paletteData: JsonObject? = null,
        difficultyData: String? = null,
    ) = CatalogRepository { name ->
        val override = when (name) {
            "hebrew-core-500.json" -> vocabularyData?.toString()
            "card-style.json" -> paletteData?.toString()
            "hebrew-word-difficulty-500.json" -> difficultyData
            else -> error("Unexpected asset: $name")
        }
        override?.byteInputStream() ?: File(assets, name).inputStream()
    }

    private fun entriesChanged(transform: (JsonArray) -> List<JsonElement>): JsonObject {
        val entries = vocabulary.getValue("entries").jsonArray
        return JsonObject(vocabulary + ("entries" to JsonArray(transform(entries))))
    }

    private fun firstEntryChanged(field: Pair<String, JsonElement>): JsonObject =
        entriesChanged { listOf(JsonObject(it.first().jsonObject + field)) + it.drop(1) }
}
