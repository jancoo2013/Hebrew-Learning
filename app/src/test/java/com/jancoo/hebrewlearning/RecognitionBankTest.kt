package com.jancoo.hebrewlearning

import com.jancoo.hebrewlearning.data.CatalogRepository
import com.jancoo.hebrewlearning.data.CatalogState
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class RecognitionBankTest {
    private val entries by lazy {
        val assets = File(checkNotNull(System.getProperty("catalogAssetsDir")))
        val original = File(checkNotNull(System.getProperty("legacyVocabularyFile")))
        (CatalogRepository { name ->
            if (name == "hebrew-core-500.json") original.inputStream() else File(assets, name).inputStream()
        }.load() as CatalogState.Ready).catalog.entries
    }

    @Test fun coversAll300WordsWithOneCorrectOption() {
        val bank = RecognitionBank.questions(entries)
        assertEquals(300, bank.size)
        assertEquals(entries.map { it.id }.toSet(), bank.keys)
        for (entry in entries) {
            val question = bank.getValue(entry.id)
            assertEquals(3, question.options.size)
            assertEquals(3, question.options.distinct().size)
            assertEquals(entry.translation, question.options[question.correct])
            val parts = question.options.flatMap { it.split(';').map(String::trim) }
            assertEquals(parts.size, parts.distinct().size)
        }
    }

    @Test fun stableWhenCatalogReordered() {
        assertEquals(RecognitionBank.questions(entries), RecognitionBank.questions(entries.reversed()))
    }

    @Test fun all524ReversePromptsHaveOneExactAnswerAndStableDistinctOptions() {
        val assets = File(checkNotNull(System.getProperty("catalogAssetsDir")))
        val catalog = (CatalogRepository { File(assets, it).inputStream() }.load() as CatalogState.Ready).catalog
        val forward = RecognitionBank.questions(catalog.entries)
        val reverse = RecognitionBank.reverseQuestions(catalog.entries)
        assertEquals(524, reverse.size)
        assertEquals(forward.keys, reverse.keys)
        assertEquals(reverse, RecognitionBank.reverseQuestions(catalog.entries.reversed()))
        for (entry in catalog.entries) {
            val q = reverse.getValue(entry.id)
            assertEquals(3, q.options.distinct().size)
            assertEquals(entry.hebrew, q.options[q.correct])
            assertTrue(q.options.all { it.isNotBlank() })
        }
        assertTrue(RecognitionBank.reverseQuestions(catalog.entries.take(1)).isEmpty())
    }

    @Test fun missingDistractorsDoNotCreateBrokenQuestions() {
        assertTrue(RecognitionBank.questions(entries.take(1)).isEmpty())
    }
    /** Exercise the actual packaged 524-unit catalog against the original 300-word fixture. */
    @Test fun expandedBankCoversAll524UnitsAndPreservesExistingQuestions() {
        val assets = File(checkNotNull(System.getProperty("catalogAssetsDir")))
        val catalog = (CatalogRepository { File(assets, it).inputStream() }.load() as CatalogState.Ready).catalog
        assertEquals(entries, catalog.entries.take(300))
        assertEquals(524, catalog.entries.size)
        val bank = RecognitionBank.questions(catalog.entries)
        assertEquals(524, bank.size)
        assertEquals(catalog.entries.map { it.id }.toSet(), bank.keys)
        assertEquals(bank, RecognitionBank.questions(catalog.entries.reversed()))
        val oldIds = entries.map { it.id }.toSet()
        assertEquals(RecognitionBank.questions(entries), bank.filterKeys { it in oldIds })
        for (entry in catalog.entries) {
            val q = bank.getValue(entry.id)
            assertEquals(3, q.options.size)
            assertTrue(q.options.all { it.isNotBlank() })
            assertEquals(entry.translation, q.options[q.correct])
            val parts = q.options.flatMap { it.split(';') }.map {
                it.trim().lowercase(java.util.Locale.ROOT).replace('ё', 'е')
            }
            assertEquals("Overlapping answers: " + entry.id, parts.size, parts.distinct().size)
        }
        // Missing distractors must not produce an incomplete question.
        assertTrue(RecognitionBank.questions(catalog.entries.filter { it.id == "he-301" }).isEmpty())
    }
}
