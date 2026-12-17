package com.jancoo.hebrewlearning

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import com.jancoo.hebrewlearning.data.*
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenInteractionRegressionTest {
    @get:Rule val compose = createComposeRule()
    private val catalog by lazy {
        val assets = File(checkNotNull(System.getProperty("catalogAssetsDir")))
        (CatalogRepository { File(assets, it).inputStream() }.load() as CatalogState.Ready).catalog
    }

    @Test fun difficultyWheelTapsAndSwipesRespectLimitsAndDisableState() {
        var level by mutableIntStateOf(3)
        var enabled by mutableStateOf(true)
        var dark by mutableStateOf(false)
        val changes = mutableListOf<Int>()
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                DifficultyWheel(level, enabled, { changes.add(it); level = it })
            }
        }
        val up = compose.onNodeWithContentDescription("Повысить сложность на один уровень")
        val down = compose.onNodeWithContentDescription("Понизить сложность на один уровень")
        repeat(3) { up.performClick() }
        up.assertIsNotEnabled()
        compose.onNodeWithContentDescription("Сложность 6 из 6").assertExists()
        compose.onNodeWithContentDescription("Сложность 6 из 6").performTouchInput { swipeDown() }
        compose.onNodeWithContentDescription("Сложность 5 из 6").assertExists()
        repeat(4) { down.performClick() }
        down.assertIsNotEnabled()
        compose.runOnIdle { dark = true; enabled = false }
        up.assertIsNotEnabled()
        down.assertIsNotEnabled()
        compose.runOnIdle { assertEquals(listOf(4,5,6,5,4,3,2,1), changes) }
    }

    @Test fun answerLocksAfterFirstSelectionAndShowsFeedbackInBothThemes() {
        var selected by mutableStateOf(false)
        var dark by mutableStateOf(false)
        var clicks = 0
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                Column {
                    DesignAnswer("Ключ", selected, true, selected) { clicks++; selected = true }
                    DesignAnswer("Окно", false, false, selected) { clicks++ }
                }
            }
        }
        compose.onNodeWithText("Ключ").performClick()
        compose.onNodeWithText("Ключ").assertIsNotEnabled()
        compose.onNodeWithText("Окно").assertIsNotEnabled()
        compose.onNodeWithText("✓").assertExists()
        compose.runOnIdle { dark = true }
        compose.onNodeWithText("Ключ").assertIsNotEnabled()
        compose.runOnIdle { assertEquals(1, clicks) }
    }

    @Test fun learningCardRevealsOnlyRussianAndHebrewWithoutEnglish() {
        val entry = catalog.entries.first { it.id == "he-163" }
        val category = catalog.categories.first { it.id == entry.categoryId }
        val reference = cardReferences.getValue(entry.id)
        var revealed by mutableStateOf(false)
        var dark by mutableStateOf(false)
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                WordCard(entry, category, revealed)
            }
        }
        compose.onNodeWithText(entry.translation).assertDoesNotExist()
        compose.onNodeWithText(reference.english).assertDoesNotExist()
        compose.runOnIdle { revealed = true }
        compose.onNodeWithText(entry.translation).assertExists()
        compose.onNodeWithText(reference.russian).assertExists()
        compose.onNodeWithText(reference.english).assertDoesNotExist()
        compose.onNodeWithText(reference.englishExample).assertDoesNotExist()
        compose.runOnIdle { dark = true }
        compose.onNodeWithText(entry.translation).assertExists()
        compose.onNodeWithText(reference.englishExample).assertDoesNotExist()
    }

    @Test fun journeyShowsSixRealBandsAndOnlyWordsIsInteractive() {
        var band by mutableIntStateOf(2)
        var dark by mutableStateOf(true)
        var clicks = 0
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                Column {
                    JourneyLevelScale(band)
                    JourneyScene(onWords = { clicks++ })
                }
            }
        }
        compose.onNodeWithContentDescription("Сложность 2 из 6").assertExists()
        journeyLetters.forEach { compose.onNodeWithText(it).assertExists() }
        compose.onNodeWithText("Живой диалог").assertHasNoClickAction()
        compose.onNodeWithText("Фразы").assertHasNoClickAction()
        compose.onNodeWithContentDescription("Слова — открыть категории").performClick()
        compose.runOnIdle { assertEquals(1, clicks); band = 6; dark = false }
        compose.onNodeWithContentDescription("Сложность 6 из 6").assertExists()
        compose.onNodeWithText("Фразы").assertHasNoClickAction()
    }

    @Test fun realPlacementAutomaticallyAdvancesAndCommitsActualDisplayedAnswers() {
        var result: Triple<Int, IntArray, IntArray>? = null
        val feedbackGates = List(5) { CompletableDeferred<Unit>() }
        val requestedDelays = mutableListOf<Long>()
        compose.setContent {
            MaterialTheme {
                PlacementScreen(catalog.entries, catalog.difficultyBands, feedbackDelay = { millis ->
                    val gate = feedbackGates[requestedDelays.size]
                    requestedDelays.add(millis)
                    gate.await()
                }) { level, words, answers ->
                    result = Triple(level, words, answers)
                }
            }
        }
        compose.onNodeWithText(Placement.labels[2]).performScrollTo().performClick()
        compose.onNodeWithText("К пяти вопросам").performScrollTo().performClick()
        // Keep the Compose clock running; only the feedback delay is controlled.
        compose.waitForIdle()
        compose.onNodeWithText("Начальная проверка").assertExists()
        compose.onNodeWithText("Слово 1 из 5").assertIsDisplayed()
        val bank = RecognitionBank.questions(catalog.entries)
        val chosen = mutableListOf<String>()
        for (i in 0..4) {
                compose.onNodeWithText("Слово ${i + 1} из 5").assertIsDisplayed()
                val options = compose.onAllNodes(isSelectable())
                options.assertCountEquals(3)
                // The displayed Hebrew word determines the valid answer, not a fixed question index.
                val visibleTexts = compose.onAllNodes(hasText("", substring = true), useUnmergedTree = true)
                    .fetchSemanticsNodes().flatMap { node ->
                        node.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text).orEmpty()
                            .map { it.text }
                    }.toSet()
                val words = catalog.entries.filter { it.hebrew in visibleTexts &&
                    bank.getValue(it.id).options.all { option -> option in visibleTexts } }
                assertEquals("Expected one word matching the displayed Hebrew and three options", 1, words.size)
                val word = words.single()
                val question = bank.getValue(word.id)
                chosen.add(word.id)
                val correct = question.options[question.correct]
                val correctOption = compose.onNode(hasText(correct) and isSelectable())
                correctOption.performScrollTo().performClick()
                compose.waitForIdle()
                compose.onNodeWithText("Правильно").assertExists()
                correctOption.assertIsSelected().assertIsNotEnabled()
                compose.onAllNodes(isSelectable()).assertCountEquals(3)
                compose.onNodeWithText("Слово ${i + 1} из 5").assertExists()
                compose.runOnIdle {
                    assertEquals(List(i + 1) { 2000L }, requestedDelays)
                    assertNull("Must not submit before feedback has ended", result)
                    assertTrue(feedbackGates[i].complete(Unit))
                }
                compose.waitForIdle()
                if (i < 4) {
                    compose.waitUntil(5_000) {
                        compose.onAllNodesWithText("Слово ${i + 2} из 5").fetchSemanticsNodes().size == 1
                    }
                }
        }
        compose.runOnIdle {
            assertEquals(List(5) { 2000L }, requestedDelays)
            val submitted = requireNotNull(result)
            assertEquals(2, submitted.first)
            assertEquals(chosen, submitted.second.map { "he-" + it.toString().padStart(3, '0') })
            assertEquals(5, submitted.second.toSet().size)
            assertArrayEquals(IntArray(5) { 1 }, submitted.third)
        }
    }
}
