package com.jancoo.hebrewlearning

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.*
import org.junit.Test

class OpenCornerStyleTest {
    @Test fun russianTypographyRegularAndOffline() {
        val t = appTypography()
        val styles = listOf(t.displayLarge, t.displayMedium, t.displaySmall, t.headlineLarge, t.headlineMedium,
            t.headlineSmall, t.titleLarge, t.titleMedium, t.titleSmall, t.bodyLarge, t.bodyMedium,
            t.bodySmall, t.labelLarge, t.labelMedium, t.labelSmall)
        styles.forEach {
            assertEquals(russianUiFont, it.fontFamily)
            assertEquals(FontWeight.Normal, it.fontWeight)
        }
    }
    @Test fun approvedOpenAnswerAndGoldTextHaveContrast() {
        fun ratio(a: Color, b: Color): Float {
            val x = a.luminance(); val y = b.luminance()
            return (maxOf(x, y) + .05f) / (minOf(x, y) + .05f)
        }
        assertEquals(Color(0xFF55B2FA), answerSky(true))
        assertEquals(Color(0xFFEBAD4D), answerGold(true))
        listOf(Color(0xFF18191B), Color(0xFF39302D), Color(0xFF40382F)).forEach {
            assertTrue(ratio(answerSky(true), it) >= 4.5f)
            assertTrue(ratio(answerGold(true), it) >= 4.5f)
        }
        assertTrue(ratio(answerSky(false), Color.White) >= 4.5f)
    }
}
