package com.jancoo.hebrewlearning

import com.jancoo.hebrewlearning.adaptive.RootExerciseMode
import com.jancoo.hebrewlearning.data.VocabularyEntry
import java.io.File
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class RootQuestionBankTest {
    private val fixture = File(checkNotNull(System.getProperty("rootBankFixtureDir")))
    private fun read(name: String) = File(fixture, name).readText(Charsets.UTF_8)
    private val source by lazy { read("hebrew-recognition-bank-680.json") }
    private val entries by lazy {
        Json.parseToJsonElement(read("linguistic-draft/hebrew-core-root-expanded.json")).jsonObject
            .getValue("entries").jsonArray.map { raw ->
                val w = raw.jsonObject
                fun text(key: String) = w.getValue(key).jsonPrimitive.content
                VocabularyEntry(text("id"), text("category"), text("he"), text("pronunciation_ru"),
                    text("ru"), null)
            }
    }
    private val bands by lazy {
        Json.parseToJsonElement(read("linguistic-draft/hebrew-root-difficulty-676.json")).jsonObject
            .getValue("entries").jsonArray.associate { raw ->
                val w = raw.jsonObject
                w.getValue("id").jsonPrimitive.content to w.getValue("band").jsonPrimitive.int
            }
    }
    private val bank by lazy { RootQuestionBank.parse(source, entries, bands) }

    @Test fun complete680SenseCoverageAndCapabilities() {
        assertEquals(680, bank.items.size)
        assertEquals(649, bank.capabilities.values.count { it.forward })
        assertEquals(31, bank.contextOnlyIds.size)
        assertEquals(624, bank.capabilities.values.count { it.reverse })
        assertEquals(141, bank.capabilities.values.count { it.recall })
        val curriculum = bank.curriculum(emptyList())
        assertEquals(bands.keys, curriculum.eligibleIds)
        assertTrue(bank.items.values.all { it.options.size == 3 && it.band == bands[it.id] })
    }

    @Test fun preservesAllNonContextLegacyDistractorIds() {
        val old = Json.parseToJsonElement(read("hebrew-recognition-bank-500.json")).jsonObject
            .getValue("entries").jsonArray
        assertEquals(524, old.size)
        val unchanged = old.count { raw ->
            val q = raw.jsonObject
            val id = q.getValue("id").jsonPrimitive.content
            val item = bank.items.getValue(id)
            item.mode == RootExerciseMode.FORWARD && item.options.map { it.id } ==
                q.getValue("options").jsonArray.map { it.jsonObject.getValue("id").jsonPrimitive.content }
        }
        assertEquals(515, unchanged)
    }

    @Test fun knownHomographsAreContextOnlyAndHaveExactTargetSpans() {
        val pairs = listOf("he-006" to "he-677", "he-050" to "he-678", "he-369" to "he-680")
        for ((a, b) in pairs) {
            for ((target, alternative) in listOf(a to b, b to a)) {
                val item = bank.items.getValue(target)
                val word = entries.single { it.id == target }
                assertEquals(RootExerciseMode.CONTEXT_RECOGNITION, item.mode)
                assertEquals(word.hebrew, item.prompt.substring(item.targetStart, item.targetStart + item.targetLength))
                assertTrue(item.options.any { it.id == alternative })
                assertNull(bank.choice(target, RootExerciseMode.FORWARD, 1))
                assertNull(bank.choice(target, RootExerciseMode.REVERSE, 1))
                assertFalse(bank.capabilities.getValue(target).recall)
            }
        }
        assertEquals("предположение", bank.items.getValue("he-680").options.first().text)
    }

    @Test fun shufflingIsDeterministicAndCorrectIndexTracksIdentity() {
        val id = "he-677"
        val modes = listOf(RootExerciseMode.CONTEXT_RECOGNITION)
        for (mode in modes) {
            val positions = (0L..30L).map { seed ->
                val q = requireNotNull(bank.choice(id, mode, seed))
                assertEquals(q, bank.choice(id, mode, seed))
                assertEquals(id, q.options[q.correctIndex].id)
                q.correctIndex
            }
            assertEquals(setOf(0, 1, 2), positions.toSet())
        }
        val reverse = requireNotNull(bank.choice("he-001", RootExerciseMode.REVERSE, 42))
        assertEquals("дом", reverse.prompt)
        assertEquals("בית", reverse.options[reverse.correctIndex].text)
        assertNull(reverse.targetStart)
        assertNull(reverse.targetLength)
    }

    @Test fun reverseAndRecallRemainConservative() {
        val allowed = SpokenPromptEligibility.ids(entries)
        assertTrue(bank.capabilities.filterValues { it.recall }.keys.all { it in allowed })
        assertTrue(bank.capabilities.filterValues { it.recall }.keys.none { it.substring(3).toInt() > 524 })
        assertTrue(bank.items.values.filter { it.reverse }.all { q ->
            q.options.none { it.id in bank.contextOnlyIds }
        })
        assertNull(bank.choice("he-001", RootExerciseMode.RECALL, 1))
    }

    @Test fun catalogOrderDoesNotChangeQuestions() {
        val reordered = RootQuestionBank.parse(source, entries.reversed(), bands)
        assertEquals(bank.items, reordered.items)
        assertEquals(bank.choice("he-001", RootExerciseMode.REVERSE, 42),
            reordered.choice("he-001", RootExerciseMode.REVERSE, 42))
    }

    private fun changed(id: String, transform: (JsonObject) -> JsonObject): String {
        val root = Json.parseToJsonElement(source).jsonObject
        val records = root.getValue("entries").jsonArray.map { raw ->
            val item = raw.jsonObject
            if (item.getValue("id").jsonPrimitive.content == id) transform(item) else item
        }
        return JsonObject(root + ("entries" to JsonArray(records))).toString()
    }

    @Test fun rejectsUnsafeContextAndMalformedSpans() {
        assertThrows(IllegalArgumentException::class.java) {
            RootQuestionBank.parse(changed("he-006") { JsonObject(it + ("mode" to JsonPrimitive("forward"))) }, entries, bands)
        }
        assertThrows(IllegalArgumentException::class.java) {
            RootQuestionBank.parse(changed("he-678") { JsonObject(it + ("target_start" to JsonPrimitive(0))) }, entries, bands)
        }
        assertThrows(IllegalArgumentException::class.java) {
            RootQuestionBank.parse(changed("he-677") { JsonObject(it + ("reverse" to JsonPrimitive(true))) }, entries, bands)
        }
    }

    @Test fun rejectsMissingVocabularyAndDuplicateChoices() {
        assertThrows(IllegalArgumentException::class.java) {
            RootQuestionBank.parse(source, entries.dropLast(1), bands)
        }
        val bad = changed("he-001") {
            val options = it.getValue("options").jsonArray
            JsonObject(it + ("options" to JsonArray(listOf(options[0], options[0], options[2]))))
        }
        assertThrows(IllegalArgumentException::class.java) { RootQuestionBank.parse(bad, entries, bands) }
        assertThrows(IllegalArgumentException::class.java) {
            RootQuestionBank.parse(changed("he-525") { JsonObject(it + ("recall" to JsonPrimitive(true))) }, entries, bands)
        }
    }

    @Test fun rejectsDifficultyAndTranslationDrift() {
        assertThrows(IllegalArgumentException::class.java) {
            RootQuestionBank.parse(source, entries, bands + ("he-001" to 6))
        }
        assertThrows(IllegalArgumentException::class.java) {
            RootQuestionBank.parse(source, entries.map { if (it.id == "he-001") it.copy(translation = "неверно") else it }, bands)
        }
    }
}
