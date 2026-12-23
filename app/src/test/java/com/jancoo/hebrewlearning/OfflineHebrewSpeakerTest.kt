package com.jancoo.hebrewlearning

import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import com.jancoo.hebrewlearning.data.VocabularyEntry
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OfflineHebrewSpeakerTest {
    private fun voice(name: String, lang: String, network: Boolean = false, missing: Boolean = false,
                      quality: Int = Voice.QUALITY_NORMAL): Voice =
        Voice(name, Locale.forLanguageTag(lang), quality, Voice.LATENCY_NORMAL, network,
            if (missing) hashSetOf(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) else hashSetOf<String>())

    @Test fun installedLocalHebrewVoicesOnly() {
        val network = voice("online", "he-IL", network = true, quality = Voice.QUALITY_VERY_HIGH)
        val missing = voice("not-installed", "he-IL", missing = true)
        val other = voice("wrong-language", "ru-RU")
        val normal = voice("normal", "he-IL")
        val legacyLocale = voice("legacy", "iw-IL", quality = Voice.QUALITY_HIGH)
        assertEquals(listOf(legacyLocale, normal),
            orderedOfflineHebrewVoices(setOf(network, missing, other, normal, legacyLocale)))
        assertTrue(orderedOfflineHebrewVoices(setOf(network, missing, other)).isEmpty())
    }

    @Test fun pronunciationUsesVocalizedTargetWhenAvailable() {
        val entry = VocabularyEntry("he-001", "home_objects", "בית", "ба́йит", "дом", "בַּיִת")
        assertEquals("בַּיִת", spokenHebrew(entry))
        assertEquals("בית", spokenHebrew(entry.copy(hebrewWithNiqqud = null)))
        assertEquals("בית", spokenHebrew(entry.copy(hebrewWithNiqqud = "")))
    }
}
