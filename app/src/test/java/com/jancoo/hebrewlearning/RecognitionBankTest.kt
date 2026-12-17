package com.jancoo.hebrewlearning

import com.jancoo.hebrewlearning.data.CatalogRepository
import com.jancoo.hebrewlearning.data.CatalogState
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class RecognitionBankTest {
    private val entries by lazy {
        val assets = File(checkNotNull(System.getProperty("catalogAssetsDir")))
        (CatalogRepository { File(assets, it).inputStream() }.load() as CatalogState.Ready).catalog.entries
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

    @Test fun missingDistractorsDoNotCreateBrokenQuestions() {
        assertTrue(RecognitionBank.questions(entries.take(1)).isEmpty())
    }
    /** Exercise the future 500-word catalog without packaging it into the 300-word APK. */
    @Test fun expandedBankCoversAll500WordsAndPreservesExistingQuestions() {
        val assets = File(checkNotNull(System.getProperty("catalogAssetsDir")))
        val expanded = File(checkNotNull(System.getProperty("expandedVocabularyFile")))
        val catalog = (CatalogRepository { name ->
            if (name == "hebrew-core-300.json") expanded.inputStream()
            else File(assets, name).inputStream()
        }.load() as CatalogState.Ready).catalog
        assertEquals(500, catalog.entries.size)
        val bank = RecognitionBank.questions(catalog.entries)
        assertEquals(500, bank.size)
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
