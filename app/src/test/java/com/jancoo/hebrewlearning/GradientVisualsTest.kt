package com.jancoo.hebrewlearning

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.jancoo.hebrewlearning.adaptive.*
import org.junit.Assert.*
import org.junit.Test

class GradientVisualsTest {
    @Test fun approvedStopsAndReadableInkPreserveAccentHue() {
        assertEquals(Color(0xFF23272C), gradientColorAt(0f))
        assertEquals(Color(0xFFC2C6CA), gradientColorAt(1f))
        assertEquals(Color(0xFF777C81), gradientColorAt(.52f))
        assertEquals(Color(0xFFCDD0D3), gradientRelatedSurface)
        assertEquals(Color(0xFFCFD2D6), gradientPronounceSurface)
        val preferred = listOf(Color.White, Color(0xFF18232A), Color(0xFF59C5FF), Color(0xFFFFD45B),
            Color(0xFFAA84FF), Color(0xFFBA4156))
        for (i in 0..100) {
            val bg = gradientColorAt(i / 100f)
            for (color in preferred) assertTrue("contrast at $i for $color",
                contrastRatio(gradientContrastInk(color, bg), bg) >= 4.48f)
        }
    }

    @Test fun oralNonmatchIsCountedButNotMislabeledAsTranslationError() {
        val events = listOf(
            Evidence("he-096", Skill.RECOGNITION, Prompt.TEXT_CHOICE, 1, Outcome.INCORRECT),
            Evidence("he-117", Skill.RECALL, Prompt.RUSSIAN_TO_HEBREW, 2, Outcome.INCORRECT),
            Evidence("he-365", Skill.RECALL, Prompt.RUSSIAN_TO_HEBREW, 3, Outcome.TECHNICAL_RETRY),
        )
        assertEquals(AssessmentDisplayCounts(0, 1, 1, 3), assessmentDisplayCounts(events))
    }
}
