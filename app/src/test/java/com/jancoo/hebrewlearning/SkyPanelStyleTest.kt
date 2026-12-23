package com.jancoo.hebrewlearning

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test

class SkyPanelStyleTest {
    private fun contrast(a: Color, b: Color): Float {
        val x = a.luminance(); val y = b.luminance()
        return (maxOf(x, y) + .05f) / (minOf(x, y) + .05f)
    }

    @Test fun neutralSurfacesAndUnifiedAccent() {
        assertEquals(Color(0xFF45B7F5), skyAccent(true))
        assertEquals(Color(0xE325282B), skyNeutralSurface(true))
        assertEquals(Color(0xBFE5E7E8), skyPromptSurface(true))
        assertTrue(skyNeutralSurface(true).alpha in 0.85f..0.92f)
        assertTrue(skyPromptSurface(true).alpha in 0.70f..0.80f)
        assertTrue(contrast(skyPromptInk, skyAccent(true)) >= 4.5f)
        assertTrue(contrast(Color.White, skyAccent(false)) >= 4.5f)
    }

    @Test fun promptAndSkipTextRemainLegibleThroughScenery() {
        for (dark in listOf(true, false)) {
            for (background in listOf(Color.Black, Color.White, Color(0xFFD79C45), Color(0xFF18191B))) {
                val options = skyNeutralSurface(dark).compositeOver(background)
                val prompt = skyPromptSurface(dark).compositeOver(background)
                assertTrue("Sky accent should remain readable: dark=$dark, background=$background",
                    contrast(skyAccent(dark), options) >= 4.5f)
                assertTrue("Prompt should remain readable: dark=$dark, background=$background",
                    contrast(skyPromptInk, prompt) >= 4.5f)
            }
        }
    }
}
