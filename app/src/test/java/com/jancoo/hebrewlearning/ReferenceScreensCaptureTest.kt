package com.jancoo.hebrewlearning

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Captures the actual application, not mockups or a second implementation of the UI. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h820dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class ReferenceScreensCaptureTest {
    @get:Rule val compose = createEmptyComposeRule()

    private fun waitFor(text: String) {
        compose.waitUntil(30_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun screenshot(name: String) {
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        assertTrue("Rendered screenshot is empty", bitmap.width > 0 && bitmap.height > 0)
        val directory = File(checkNotNull(System.getProperty("referenceScreensDir")))
        check(directory.mkdirs() || directory.isDirectory)
        val target = File(directory, name + ".png")
        target.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        assertTrue(target.length() > 1024)
    }

    @Test fun actualWelcomeAndPlacementScreens() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        assertTrue(prefs.edit().clear().putInt("theme", 2).putString("learner_name", "Ученик").commit())
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Добро пожаловать!")
            screenshot("01-welcome")
            compose.onNodeWithText("Начать").performScrollTo().performClick()
            waitFor("Какой у тебя уровень иврита?")
            screenshot("02-placement")
            assertTrue(prefs.getBoolean("welcome_complete", false))
            assertEquals("Ученик", prefs.getString("learner_name", null))
            assertFalse(prefs.getBoolean("placement_complete", false))
        }
    }

    @Test fun actualHomeLearningProgressDictionarySettingsScreens() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        assertTrue(prefs.edit().clear().putBoolean("placement_complete", true).putInt("placement_band", 2)
            .putInt("theme", 2).putLong("viewed_he-196", 1L)
            .putString("study_queue_food_drink", "he-196").putInt("study_pos_food_drink", 0).commit())
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Подробнее  ›")
            screenshot("03-home")
            compose.onNodeWithContentDescription("Слова — открыть категории").performScrollTo().performClick()
            waitFor("Категории слов")
            compose.onNodeWithText("Еда и напитки").performScrollTo().performClick()
            waitFor("Показать перевод")
            screenshot("04-learning")
            compose.onNodeWithText("Назад").performClick()
            waitFor("Подробнее  ›")
            compose.onNodeWithText("Проверка").performClick()
            waitFor("Автоматическая адаптация включена")
            waitFor("Выбери перевод")
            screenshot("05-assessment")
            compose.onNodeWithText("Пропустить").performScrollTo().performClick()
            waitFor("Скажи на иврите")
            compose.onNodeWithText("Слово 2 из 10").performScrollTo()
            screenshot("06-oral-recall")
            compose.onNode(hasText("Прогресс") and isSelectable()).performClick()
            waitFor("Мой прогресс")
            screenshot("09-progress")
            compose.onNodeWithContentDescription("Открыть изученные слова").performScrollTo().performClick()
            waitFor("Словарь иврита")
            waitFor("яблоко")
            screenshot("07-dictionary")
            compose.onNodeWithText("яблоко").performScrollTo().performClick()
            waitFor("Пример")
            screenshot("08-word-detail")
            compose.onNode(hasText("Настройки") and isSelectable()).performClick()
            waitFor("Тёмная")
            screenshot("10-settings")
        }
    }
}
