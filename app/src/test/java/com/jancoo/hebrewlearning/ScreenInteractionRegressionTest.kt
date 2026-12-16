package com.jancoo.hebrewlearning

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.jancoo.hebrewlearning.data.*
import java.io.File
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
}
