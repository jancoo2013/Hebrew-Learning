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
}
