package com.jancoo.hebrewlearning

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Test

class SandstonePanelStyleTest {
    private fun contrast(a: Color, b: Color): Float {
        val first = a.luminance()
        val second = b.luminance()
        return (maxOf(first, second) + .05f) / (minOf(first, second) + .05f)
    }

    @Test fun approvedSandstoneColorsAndSmallCorners() {
        assertEquals(4.dp, panelCorner)
        assertEquals(Color(0xFFE8C78C), sandstoneAccent(true))
        assertEquals(Color(0xFF9D804E), sandstoneBorder(true))
        assertEquals(Color(0xDB28241F), sandstoneSurface(true))
        assertTrue(sandstoneSurface(true).alpha in 0.83f..0.89f)
        assertTrue(sandstoneSurface(false).alpha in 0.90f..0.95f)
    }

    @Test fun translucentPanelsRetainContrastOverBrightAndDarkScenery() {
        for (dark in listOf(true, false)) {
            val ink = if (dark) Color(0xFFE9E9E9) else Color(0xFF152642)
            for (background in listOf(Color.Black, Color.White, Color(0xFFD79C45), Color(0xFF18191B))) {
                val surface = sandstoneSurface(dark).compositeOver(background)
                for (text in listOf(ink, sandstoneAccent(dark), sandstoneSecondaryText(dark))) {
                    assertTrue("Contrast must be at least 4.5:1: dark=$dark background=$background text=$text",
                        contrast(text, surface) >= 4.5f)
                }
            }
        }
    }
}
