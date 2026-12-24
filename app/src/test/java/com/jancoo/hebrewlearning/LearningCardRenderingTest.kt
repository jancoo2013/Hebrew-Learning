package com.jancoo.hebrewlearning

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.jancoo.hebrewlearning.data.CatalogRepository
import com.jancoo.hebrewlearning.data.CatalogState
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h820dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LearningCardRenderingTest {
    @get:Rule val compose = createComposeRule()
    private val generated = File(checkNotNull(System.getProperty("catalogAssetsDir")))
    private val catalog = (CatalogRepository({ generated.resolve(it).inputStream() }, true)
        .load() as CatalogState.Ready).catalog
    private val source = File(checkNotNull(System.getProperty("rootBankFixtureDir")))
    private val families = loadLearningCardFamilies(source
        .resolve("../app/src/main/assets/root-card-presentation.json").readText())

    @Test fun approvedCardsAndEdgeCasesRenderThroughProductionComponents() {
        // The ten approved targets, the two main reference cards, and long/narrow/large-font cases.
        val targets = listOf("he-001", "he-002", "he-223", "he-091", "he-108", "he-185", "he-167",
            "he-253", "he-093", "he-102", "he-196", "he-094", "he-003", "he-064",
            "he-501", "he-677", "he-650")
        val familyTargets = setOf("he-091", "he-108", "he-093", "he-102", "he-094", "he-003", "he-064")
        var id by mutableStateOf(targets.first())
        var shown by mutableStateOf(true)
        var restricted by mutableStateOf<Set<String>?>(null)
        lateinit var view: View
        compose.setContent {
            view = LocalView.current.rootView
            val entry = catalog.entries.first { it.id == id }
            val category = catalog.categories.first { it.id == entry.categoryId }
            val narrow = id in setOf("he-501", "he-677", "he-650")
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, if (narrow) 1.35f else 1f)) {
                MaterialTheme(colorScheme = appColorScheme(true), typography = appTypography()) {
                    Box(Modifier.fillMaxSize()) {
                        JerusalemBackdrop(Modifier.matchParentSize())
                        Column(Modifier.width(if (narrow) 285.dp else 393.dp)
                            .verticalScroll(rememberScrollState()).padding(16.dp)) {
                            if (id in familyTargets) LearningWordCard(entry, category, shown, restricted)
                            else WordCard(entry, category, shown)
                        }
                    }
                }
            }
        }
        for ((i, target) in targets.withIndex()) {
            compose.runOnIdle { id = target }
            val word = catalog.entries.first { it.id == target }
            val family = families[target]?.takeIf { target in familyTargets }
            compose.onNodeWithTag(if (family == null) "standalone-learning-card" else "root-family-card").assertExists()
            val categoryTitle = catalog.categories.first { it.id == word.categoryId }.title
            compose.onNodeWithText(categoryTitle).assertDoesNotExist()
            assertCardText(word.hebrew, hebrew = true)
            assertCardText(word.pronunciation)
            assertCardText(word.translation)
            family?.primary?.forEach {
                assertCardText(it.hebrew, hebrew = true)
                assertCardText(it.pronunciation)
                assertCardText(it.translation)
            }
            if (isTextOnlyLearningCard(target)) {
                compose.onNodeWithTag("transparent-learning-card").assertExists()
                compose.onNodeWithTag("learning-card-art-missing").assertDoesNotExist()
            } else if (learningCardArt(target) == null) {
                compose.onNodeWithTag("learning-card-art-missing").assertExists()
            } else {
                compose.waitUntil(10_000) {
                    compose.onAllNodesWithTag("learning-card-art").fetchSemanticsNodes().size == 1
                }
            }
            saveScreenshot(view, "HEB-09A-%02d-%s".format(i + 1, target))
        }

        val family = families.getValue("he-094")
        compose.runOnIdle { id = "he-094"; shown = false }
        compose.onNodeWithTag("standalone-learning-card").assertExists()
        compose.onNodeWithTag("root-family-card").assertDoesNotExist()
        compose.onNodeWithText(family.anchor.translation).assertDoesNotExist()
        family.primary.forEach { compose.onNodeWithText(it.hebrew).assertDoesNotExist() }
        compose.runOnIdle { restricted = setOf(family.anchor.id, family.primary.first().id); shown = true }
        compose.onNodeWithTag("root-family-card").assertExists()
        compose.onNodeWithText(family.anchor.translation).assertExists()
        compose.onNodeWithText(family.primary.first().hebrew).assertExists()
        compose.onNodeWithText(family.primary.last().hebrew).assertDoesNotExist()
    }

    @Test fun courseCardShowsUnstudiedRelativesImmediatelyAndWeakVerbForms() {
        var id by mutableStateOf("he-455")
        var known by mutableStateOf(emptySet<String>())
        lateinit var view: View
        compose.setContent {
            view = LocalView.current.rootView
            val entry = catalog.entries.first { it.id == id }
            val category = catalog.categories.first { it.id == entry.categoryId }
            MaterialTheme(colorScheme = appColorScheme(true), typography = appTypography()) {
                Box(Modifier.fillMaxSize()) {
                    JerusalemBackdrop(Modifier.matchParentSize())
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                        LearningWordCard(entry, category, revealed = true, studyContext = known)
                    }
                }
            }
        }
        compose.onNodeWithText("להשתפר").assertExists()
        compose.onNodeWithText("שיפור").assertExists()
        compose.onNodeWithText("משופר").assertExists()
        saveScreenshot(view, "HEB-study-family-he-455")
        compose.runOnIdle { known = setOf("he-652"); id = "he-101" }
        compose.onNodeWithText("לחכות").assertExists()
        compose.onNodeWithText("מחכה").assertExists()
        compose.onNodeWithText("חיכיתי").assertExists()
    }

    @Test fun transparentCardsKeepAnswersHiddenUntilReveal() {
        var show by mutableStateOf(false)
        var id by mutableStateOf("he-057")
        compose.setContent {
            val entry = catalog.entries.first { it.id == id }
            val category = catalog.categories.first { it.id == entry.categoryId }
            MaterialTheme(colorScheme = appColorScheme(true), typography = appTypography()) {
                Column(Modifier.width(270.dp).verticalScroll(rememberScrollState())) {
                    WordCard(entry, category, show)
                }
            }
        }
        compose.onNodeWithText("сейчас").assertDoesNotExist()
        compose.onNodeWithText("עכשיו או מחר?").assertDoesNotExist()
        compose.onNodeWithText("ахша́в о маха́р?").assertDoesNotExist()
        for (key in listOf("he-036", "he-057", "he-650", "he-345", "he-342", "he-010")) {
            compose.runOnIdle { id = key; show = true }
            val word = catalog.entries.first { it.id == key }
            val example = textCardExamples.getValue(key)
            compose.onNodeWithTag("learning-card-art-missing").assertDoesNotExist()
            assertCardText(word.hebrew, hebrew = true)
            assertCardText(word.translation)
            assertCardText(example.hebrew, hebrew = true)
            assertCardText(example.pronunciation)
            example.numeral?.let { compose.onNodeWithText(it).assertExists() }
        }
    }

    /** A55 regression: every production card is laid out and rendered at a compact
     * mobile width, using the actual root-family and swipe components. The audit
     * sheets are diagnostic thumbnails, not a replacement for the full-size captures. */
    @Test
    @Config(qualifiers = "w360dp-h800dp-xhdpi")
    fun all627ProductionCardsHaveReadableContentAndUnclippedShadowSpace() {
        val targets = catalog.entries.filter { hasLearningCard(it.id) }
        assertEquals(627, targets.size)
        val extras = loadStudyFamilyExtras(source.resolve("../app/src/main/assets/root-card-study-extras.json").readText(), families)
        var id by mutableStateOf(targets.first().id)
        lateinit var view: View
        compose.setContent {
            view = LocalView.current.rootView
            val entry = catalog.entries.first { it.id == id }
            val category = catalog.categories.first { it.id == entry.categoryId }
            MaterialTheme(colorScheme = appColorScheme(true), typography = appTypography()) {
                GradientEnvironment {
                    Box(Modifier.fillMaxSize()) {
                        GradientBackdrop(Modifier.matchParentSize())
                        key(id) {
                            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                                LessonProgress(0, 5, continuous = true)
                                androidx.compose.material3.Text("Новое слово")
                                Spacer(Modifier.height(8.dp))
                                StudyCardSwipe(onNext = {}) {
                                    LearningWordCard(entry, category, true, studyContext = emptySet())
                                }
                                Spacer(Modifier.height(8.dp))
                                ReferenceButton(onClick = {}) { UiText("Озвучить") }
                            }
                        }
                    }
                }
            }
        }
        val directory = File(checkNotNull(System.getProperty("referenceScreensDir")), "card-audit")
        check(directory.mkdirs() || directory.isDirectory)
        val report = StringBuilder("word_id,related_count,art_loaded\n")
        val cellW = 144
        val cellH = 320
        val columns = 8
        val rows = 5
        var sheet: Bitmap? = null
        var sheetNo = 0
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        try {
            for ((index, word) in targets.withIndex()) {
                compose.runOnIdle { id = word.id }
                val family = findStudyFamily(word, families, extras)
                val relatives = family?.studyPrimary(extras[word.id].orEmpty(), emptySet()).orEmpty()
                val hasArt = learningCardArt(word.id) != null
                if (hasArt) {
                    compose.waitUntil(10_000) {
                        compose.onAllNodesWithTag("learning-card-art").fetchSemanticsNodes().size == 1
                    }
                } else compose.onNodeWithTag("transparent-learning-card").assertExists()
                compose.onNodeWithTag("study-swipe-card").assertExists()
                // Inspect the shaped layouts, not just string data in the dictionary.
                val expected = listOf(word.hebrew, word.pronunciation, word.translation) +
                    relatives.flatMap { listOf(it.hebrew, it.pronunciation, it.translation) }
                for (label in expected.distinct()) {
                    val layouts = mutableListOf<TextLayoutResult>()
                    compose.onAllNodesWithText(label).onFirst().performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                    val layout = layouts.single()
                    val paragraph = layout.multiParagraph
                    assertFalse("${word.id}: truncated text $label", paragraph.didExceedMaxLines)
                    assertTrue("${word.id}: text exceeds width $label", paragraph.width <= layout.size.width + 1)
                    assertTrue("${word.id}: text exceeds height $label", paragraph.height <= layout.size.height + 1)
                }
                if (relatives.size >= 2) {
                    val left = compose.onNodeWithTag("related-word-" + relatives[0].id).performScrollTo().assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                    val right = compose.onNodeWithTag("related-word-" + relatives[1].id).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                    assertTrue("${word.id}: equal related-tile heights", kotlin.math.abs(left.height - right.height) <= 1f)
                    assertTrue("${word.id}: equal related-tile bottoms", kotlin.math.abs(left.bottom - right.bottom) <= 1f)
                }
                // Scroll to the action so the lower card edge and shadows are on-screen.
                compose.onNodeWithText("Озвучить").performScrollTo().assertIsDisplayed()
                report.append(word.id).append(',').append(relatives.size).append(',').append(hasArt).append('\n')
                if (index % (columns * rows) == 0) {
                    sheet = Bitmap.createBitmap(cellW * columns, cellH * rows, Bitmap.Config.ARGB_8888)
                    sheet!!.eraseColor(android.graphics.Color.DKGRAY)
                    sheetNo++
                }
                compose.runOnIdle {
                    val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                    try {
                        view.draw(Canvas(bitmap))
                        val cell = index % (columns * rows)
                        val x = cell % columns * cellW
                        val y = cell / columns * cellH
                        Canvas(requireNotNull(sheet)).drawBitmap(bitmap, null, Rect(x, y, x+cellW-2, y+cellH-2), paint)
                    } finally { bitmap.recycle() }
                }
                if ((index + 1) % (columns * rows) == 0 || index == targets.lastIndex) {
                    val current = requireNotNull(sheet)
                    File(directory, "audit-%02d.jpg".format(sheetNo)).outputStream().use {
                        assertTrue(current.compress(Bitmap.CompressFormat.JPEG, 88, it))
                    }
                    current.recycle()
                    sheet = null
                }
            }
        } finally {
            sheet?.recycle()
            File(directory, "all-card-layouts.csv").writeText(report.toString())
        }
    }

    private fun assertCardText(text: String, hebrew: Boolean = false) {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val result = layouts.single()
        // Compose reports subpixel line-height rounding as overflow on some Robolectric fonts.
        val paragraph = result.multiParagraph
        assertFalse("Lines were truncated: $text", paragraph.didExceedMaxLines)
        assertTrue("Text exceeds measured width: $text (${paragraph.width} > ${result.size.width})", paragraph.width <= result.size.width + 1)
        assertTrue("Text exceeds measured height: $text (${paragraph.height} > ${result.size.height})", paragraph.height <= result.size.height + 1)
        if (hebrew) assertEquals(ResolvedTextDirection.Rtl, result.getParagraphDirection(0))
    }

    private fun saveScreenshot(view: View, name: String) = compose.runOnIdle {
        val directory = File(checkNotNull(System.getProperty("referenceScreensDir")), "HEB-09A")
        check(directory.mkdirs() || directory.isDirectory)
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        try {
            view.draw(Canvas(bitmap))
            File(directory, "$name.png").outputStream().use {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            bitmap.recycle()
        }
    }
}
