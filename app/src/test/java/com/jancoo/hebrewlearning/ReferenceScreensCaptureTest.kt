package com.jancoo.hebrewlearning

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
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
class ReferenceScreensCaptureTest {
    @get:Rule val compose = createEmptyComposeRule()

    private fun waitFor(text: String) {
        try {
            compose.waitUntil(30_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        } catch (e: Exception) {
            throw AssertionError("Expected actual screen containing: " + text + "\n" + compose.onRoot().printToString(), e)
        }
    }

    private fun screenshot(scenario: ActivityScenario<MainActivity>, name: String) {
        compose.waitForIdle()
        // PixelCopy-based Compose capture timed out under Robolectric in R7.
        // Draw the actual measured activity view hierarchy on the UI thread.
        var captured: Bitmap? = null
        scenario.onActivity { activity ->
            val view = activity.window.decorView
            check(view.width > 0 && view.height > 0) { "Activity view is not laid out" }
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            captured = bitmap
        }
        val bitmap = checkNotNull(captured)
        assertTrue("Rendered screenshot is empty", bitmap.width > 0 && bitmap.height > 0)
        val directory = File(checkNotNull(System.getProperty("referenceScreensDir")))
        check(directory.mkdirs() || directory.isDirectory)
        val target = File(directory, name + ".png")
        target.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        assertTrue(target.length() > 1024)
        bitmap.recycle()
    }

    @Test fun actualWelcomeAndPlacementScreens() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        assertTrue(prefs.edit().clear().putInt("theme", 2).putString("learner_name", "Ученик").commit())
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor("Добро пожаловать!")
            screenshot(scenario, "01-welcome")
            compose.onNodeWithText("Начать").performScrollTo().performClick()
            waitFor("Какой у тебя уровень иврита?")
            screenshot(scenario, "02-placement")
            assertTrue(prefs.getBoolean("welcome_complete", false))
            assertEquals("Ученик", prefs.getString("learner_name", null))
            assertFalse(prefs.getBoolean("placement_complete", false))
        }
    }

    @Test fun actualHomeLearningProgressDictionarySettingsScreens() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        assertTrue(prefs.edit().clear().putBoolean("placement_complete", true).putInt("placement_band", 2).putInt("placement_level", 2)
            .putInt("theme", 2).putLong("viewed_he-196", 1L)
            .putString("study_queue_food_drink", "he-196").putInt("study_pos_food_drink", 0).commit())
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor("Подробнее  ›")
            screenshot(scenario, "03-home")
            compose.onNodeWithContentDescription("Ручная регулировка сложности").assertIsDisplayed().performClick()
            compose.onNodeWithContentDescription("Повысить сложность на один уровень").assertIsDisplayed().performClick()
            compose.waitUntil(30_000) { prefs.getInt("difficulty_current", 0) == 3 }
            // The home scale remains composed behind the dialog. Assert the
            // wheel inside the dialog separately, then the updated home scale.
            val dialogBand = hasContentDescription("Сложность 3 из 6") and hasAnyAncestor(isDialog())
            compose.waitUntil(30_000) { compose.onAllNodes(dialogBand).fetchSemanticsNodes().size == 1 }
            compose.onNode(dialogBand).assertIsDisplayed()
            compose.onNodeWithText("Готово").assertIsEnabled().performClick()
            compose.onNodeWithText("Сложность 3 из 6").assertIsDisplayed()
            compose.onNodeWithContentDescription("Прогресс до следующей главы").assertExists()
            compose.onNodeWithText("Самостоятельное обучение по категориям").performScrollTo().performClick()
            waitFor("Категории слов")
            compose.onNodeWithText("Еда и напитки").performScrollTo().performClick()
            waitFor("Показать перевод")
            screenshot(scenario, "04-learning")
            compose.onNodeWithText("Назад").performClick()
            waitFor("Подробнее  ›")
            compose.onNodeWithText("Проверка").performClick()
            waitFor("Автоматическая адаптация включена")
            compose.onNodeWithContentDescription("Повысить сложность на один уровень").assertIsDisplayed()
            compose.onNodeWithContentDescription("Понизить сложность на один уровень").assertIsDisplayed()
            compose.onNodeWithContentDescription("Сложность 3 из 6").assertIsDisplayed()
            var recognitionCaptured = false
            var recallCaptured = false
            // Actual adaptive planner decides order. Do not assume a fixed second question.
            for (i in 1..10) {
                waitFor("Слово " + i + " из 10")
                compose.waitUntil(30_000) {
                    compose.onAllNodesWithText("Выбери перевод").fetchSemanticsNodes().isNotEmpty() ||
                        compose.onAllNodesWithText("Скажи на иврите").fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNodeWithText("Слово " + i + " из 10").performScrollTo()
                if (!recognitionCaptured &&
                    compose.onAllNodesWithText("Выбери перевод").fetchSemanticsNodes().isNotEmpty()) {
                    screenshot(scenario, "05-assessment")
                    recognitionCaptured = true
                }
                if (!recallCaptured &&
                    compose.onAllNodesWithText("Скажи на иврите").fetchSemanticsNodes().isNotEmpty()) {
                    screenshot(scenario, "06-oral-recall")
                    recallCaptured = true
                }
                if (recognitionCaptured && recallCaptured) break
                compose.onNodeWithText("Пропустить").performScrollTo().performClick()
            }
            assertTrue("Both real assessment modes must be rendered", recognitionCaptured && recallCaptured)
            compose.onNode(hasText("Прогресс") and isSelectable()).performClick()
            waitFor("Мой прогресс")
            screenshot(scenario, "09-progress")
            compose.onNodeWithContentDescription("Открыть изученные слова").performScrollTo().performClick()
            waitFor("Словарь иврита")
            waitFor("яблоко")
            screenshot(scenario, "07-dictionary")
            compose.onNodeWithText("яблоко").performScrollTo().performClick()
            waitFor("Пример")
            screenshot(scenario, "08-word-detail")
            compose.onNode(hasText("Настройки") and isSelectable()).performClick()
            waitFor("Тёмная")
            screenshot(scenario, "10-settings")
        }
    }
}
