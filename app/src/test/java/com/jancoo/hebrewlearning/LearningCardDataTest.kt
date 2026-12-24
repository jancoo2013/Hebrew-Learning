package com.jancoo.hebrewlearning

import com.jancoo.hebrewlearning.data.CatalogRepository
import com.jancoo.hebrewlearning.data.CatalogState
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.*
import org.junit.Test

class LearningCardDataTest {
    private val source = File(checkNotNull(System.getProperty("rootBankFixtureDir")))
    private val main = source.resolve("../app/src/main")
    private val draft = source.resolve("linguistic-draft")
    private val generated = File(checkNotNull(System.getProperty("catalogAssetsDir")))
    private val catalog = (CatalogRepository({ generated.resolve(it).inputStream() }, true)
        .load() as CatalogState.Ready).catalog
    private val words = catalog.entries.associate { it.id to LearningCardWord.from(it) }
    private val snapshot = main.resolve("assets/root-card-presentation.json").readText()

    private fun records(file: File, key: String) =
        Json.parseToJsonElement(file.readText()).jsonObject.getValue(key).jsonArray.map { it.jsonObject }

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
    private fun JsonObject.ids(key: String) = getValue(key).jsonArray.map { it.jsonPrimitive.content }
    private fun JsonObject.indices() = getValue("indices").jsonArray.map { it.jsonPrimitive.int }
    private fun unpointed(text: String) = text.filterNot { it in '\u0591'..'\u05C7' &&
        Character.getType(it) == Character.NON_SPACING_MARK.toInt() }

    @Test fun solarLettersOnlyHighlightNonRootPositions() {
        val word = LearningCardWord("sample", "לכתוב", "лихтов", "писать", listOf(1, 2, 4))
        val annotated = solarLearningHebrew(word)
        assertEquals(word.hebrew, annotated.text)
        assertEquals(5, annotated.spanStyles.size)
        for (span in annotated.spanStyles) {
            if (span.start in word.rootIndices) assertEquals(androidx.compose.ui.graphics.Color(0xFF9FDCFF), span.item.color)
            else assertEquals(androidx.compose.ui.graphics.Color.Unspecified, span.item.color)
        }
        assertTrue(solarLearningHebrew(word.copy(rootIndices = emptyList())).spanStyles.isEmpty())
    }

    @Test fun allStandalonePresentationsMatchCanonicalVocabulary() {
        val entries = records(draft.resolve("hebrew-core-root-expanded.json"), "entries")
        val linguistic = records(draft.resolve("hebrew-linguistic-metadata-680.json"), "word_metadata")
        assertEquals(680, entries.size)
        assertEquals(680, linguistic.size)
        assertEquals(words.keys, linguistic.map { it.text("id") }.toSet())
        assertEquals((1..680).map { "he-" + it.toString().padStart(3, '0') }.toSet(), words.keys)
        assertEquals(680, catalog.entries.size)
        for (entry in entries) {
            val id = entry.text("id")
            val word = words.getValue(id)
            assertEquals(id, entry.text("category"), catalog.entries.first { it.id == id }.categoryId)
            assertEquals(id, entry.text("he"), annotatedLearningHebrew(word).text)
            assertEquals(id, unpointed(word.hebrew), word.hebrew)
            assertEquals(id, entry.text("pronunciation_ru"), word.pronunciation)
            assertEquals(id, entry.text("ru"), word.translation)
            assertTrue(id, annotatedLearningHebrew(word).spanStyles.isEmpty())
        }
    }

    @Test fun allFamiliesUseExactPrimaryMembersAndAuditedLogicalIndices() {
        val families = loadLearningCardFamilies(snapshot)
        val canonical = records(draft.resolve("hebrew-root-cards.json"), "cards")
        val saved = Json.parseToJsonElement(snapshot).jsonArray.map { it.jsonObject }.associateBy { it.text("anchor_id") }
        assertEquals(116, families.size)
        assertEquals(families.keys, canonical.map { it.text("anchor_id") }.toSet())
        for (card in canonical) {
            val id = card.text("anchor_id")
            val family = families.getValue(id)
            val members = listOf(family.anchor) + family.primary
            val spans = card.getValue("root_spans").jsonArray.map { it.jsonObject }
                .associate { it.text("word_id") to it.indices() }
            assertEquals(id, card.text("root"), family.root)
            assertEquals(id, listOf(id) + card.ids("primary_member_ids"), members.map { it.id })
            assertTrue(id, family.visiblePrimary(card.ids("extension_member_ids").toSet()).isEmpty())
            assertTrue(id, family.visiblePrimary(setOf(id)).isEmpty())
            for (raw in saved.getValue(id).getValue("words").jsonArray.map { it.jsonObject }) {
                val word = members.single { it.id == raw.text("id") }
                val expected = spans.getValue(word.id)
                assertEquals(word.id, expected, raw.indices())
                assertTrue("$id/${word.id}: ${family.root} ${word.hebrew} $expected",
                    validRootIndices(word.hebrew, family.root, expected))
                assertEquals(word.id, expected, word.rootIndices)
                assertEquals(word.id, words.getValue(word.id), word.copy(rootIndices = emptyList()))
                assertEquals(word.id, unpointed(word.hebrew), word.hebrew)
                val annotated = annotatedLearningHebrew(word)
                assertEquals(word.hebrew, annotated.text)
                assertEquals(expected.map { it to it + 1 }, annotated.spanStyles.map { it.start to it.end })
            }
        }
        assertEquals(mapOf(0 to 8, 1 to 46, 2 to 58, 3 to 4), families.values.groupingBy { it.primary.size }.eachCount())
        assertEquals(listOf(1, 2, 4), families.getValue("he-094").anchor.rootIndices)
    }

    @Test fun courseShowsAtLeastTwoRelatedFormsForAllVerbFamiliesWithoutAddingStudyTargets() {
        val families = loadLearningCardFamilies(snapshot)
        val extras = loadStudyFamilyExtras(main.resolve("assets/root-card-study-extras.json").readText(), families)
        assertEquals(116, families.size)
        for ((id, family) in families) {
            val display = family.studyPrimary(extras[id].orEmpty(), emptySet())
            assertTrue("$id: expected 2–3 relatives", display.size in 2..3)
            assertEquals(display.size, display.map { it.hebrew }.distinct().size)
            assertTrue(display.none { it.id == id || it.hebrew == family.anchor.hebrew })
            for (form in extras[id].orEmpty()) {
                assertTrue(validRootIndices(form.hebrew, family.root, form.rootIndices))
                if (form.id.startsWith("form-")) {
                    assertFalse(words.containsKey(form.id))
                } else {
                    assertEquals(words.getValue(form.id), form.copy(rootIndices = emptyList()))
                }
            }
        }
        val improve = families.getValue("he-455")
        assertEquals(listOf("שיפור", "משופר"), improve.studyPrimary(extras["he-455"].orEmpty(), emptySet()).map { it.hebrew })
        val learned = setOf("he-652")
        assertEquals("משופר", improve.studyPrimary(extras["he-455"].orEmpty(), learned).first().hebrew)
        assertFalse(extras.values.flatten().any { it.id == "he-573" })
    }

    @Test fun radicalValidationHandlesWeakRootsFinalFormsAndWrongIndices() {
        assertTrue(validRootIndices("לקחת", "לקח", listOf(1, 2)))
        assertTrue(validRootIndices("מלך", "מלכ", listOf(0, 1, 2)))
        assertTrue(validRootIndices("לשמוע", "שׁמע", listOf(1, 2, 4)))
        assertFalse(validRootIndices("ללמוד", "למד", listOf(0, 1, 4)))
        assertFalse(validRootIndices("ללמוד", "למד", listOf(1, 2, 5)))
        assertFalse(validRootIndices("ללמוד", "למד", listOf(2, 1, 4)))
        assertFalse(validRootIndices("ללמוד", "למד", listOf(1, 1, 4)))
    }

    @Test fun approvedReferencesAndLocalArtworkResolveByExactVocabularyId() {
        val reference = source.resolve("../design/reference/learning-cards-approved/ten-card-reference.json")
        val inventory = source.resolve("../design/illustrations/inventory.json")
        val approved = records(reference, "cards")
        assertEquals(10, approved.size)
        val families = loadLearningCardFamilies(snapshot)
        for (item in approved) {
            val word = words.getValue(item.text("id"))
            assertEquals(word.hebrew, item.text("he"))
            assertEquals(word.pronunciation, item.text("pronunciation_ru"))
            assertEquals(word.translation, item.text("ru"))
            val referenceFamily = item.getValue("root_family")
            if (referenceFamily != JsonNull) {
                val family = families.getValue(word.id)
                val referenceWords = referenceFamily.jsonObject.getValue("words").jsonArray
                assertEquals(referenceFamily.jsonObject.text("root"), family.root)
                assertEquals(listOf(family.anchor) + family.primary, referenceWords.map {
                    val record = it.jsonObject
                    LearningCardWord(record.text("id"), record.text("he"), record.text("pronunciation"),
                        record.text("ru"), record.indices())
                })
            }
        }
        val saved = records(inventory, "words").filter {
            it.getValue("production").jsonObject.text("status") == "saved"
        }.map { it.text("id") }.toSet()
        val mapped = words.keys.filter { learningCardArt(it) != null }
        assertEquals(627, saved.size)
        assertEquals(saved, words.keys.filter(::hasLearningCard).toSet())
        assertEquals(saved - textCardExamples.keys, mapped.toSet())
        assertEquals(461, mapped.size)
        assertEquals(166, textCardExamples.size)
        assertEquals("бли сука́р", textCardExamples.getValue("he-036").pronunciation)
        assertEquals(15, textCardExamples.values.count { it.numeral != null })
        for ((id, example) in textCardExamples) {
            assertTrue(id, words.getValue(id).hebrew in example.hebrew)
            assertNull(id, learningCardArt(id))
            assertTrue(id, example.pronunciation.any { it in 'а'..'я' })
            assertTrue(id, example.hebrew.isNotBlank() && example.russian.isNotBlank())
        }
        assertNotNull(learningCardArt("he-001"))
        assertNotNull(learningCardArt("he-104"))
        assertNull(learningCardArt("he-999"))
        val manifests = source.resolve("../app/src").walkTopDown().filter { it.name == "AndroidManifest.xml" }.toList()
        assertTrue(manifests.isNotEmpty())
        assertTrue(manifests.none { "android.permission.INTERNET" in it.readText() })
    }
}
