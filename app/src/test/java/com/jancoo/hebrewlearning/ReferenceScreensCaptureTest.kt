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

    @Test fun actualWelcomeAndPlacementScreens() = captureWelcome(2, "")

    private fun captureWelcome(theme: Int, prefix: String) {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        assertTrue(prefs.edit().clear().putInt("theme", theme).putString("learner_name", "Ученик").commit())
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor("Добро пожаловать!")
            screenshot(scenario, prefix + "01-welcome")
            compose.onNodeWithText("Начать").performScrollTo().performClick()
            waitFor("Какой у тебя уровень иврита?")
            screenshot(scenario, prefix + "02-placement")
            assertTrue(prefs.getBoolean("welcome_complete", false))
            assertEquals("Ученик", prefs.getString("learner_name", null))
            assertFalse(prefs.getBoolean("placement_complete", false))
        }
    }

    @Test fun actualHomeLearningProgressDictionarySettingsScreens() = captureMainScreens(2, "")

    private fun captureMainScreens(theme: Int, prefix: String) {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        assertTrue(prefs.edit().clear().putBoolean("placement_complete", true).putInt("placement_band", 2).putInt("placement_level", 2)
            .putInt("theme", theme).putLong("viewed_he-196", 1L)
            .putString("study_queue_food_drink", "he-196").putInt("study_pos_food_drink", 0).commit())
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.waitUntil(30_000) {
                compose.onAllNodes(hasTestTag("journey-start") and isEnabled()).fetchSemanticsNodes().size == 1
            }
            compose.waitUntil(30_000) {
                compose.onAllNodes(hasTestTag("journey-start") and isEnabled()).fetchSemanticsNodes().size == 1
            }
            compose.onAllNodes(hasTestTag("journey-start") and hasText("Обучение")).assertCountEquals(1)
            compose.onNodeWithTag("journey-start").assertIsEnabled()
            screenshot(scenario, prefix + "03-home")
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
            compose.waitUntil(30_000) { compose.onAllNodesWithTag("study-swipe-card").fetchSemanticsNodes().size == 1 }
            compose.onNodeWithText("Показать перевод").assertDoesNotExist()
            screenshot(scenario, prefix + "04-learning")
            compose.onNodeWithText("Назад").performClick()
            compose.waitUntil(30_000) {
                compose.onAllNodes(hasTestTag("journey-start") and isEnabled()).fetchSemanticsNodes().size == 1
            }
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
                    screenshot(scenario, prefix + "05-assessment")
                    recognitionCaptured = true
                }
                if (!recallCaptured &&
                    compose.onAllNodesWithText("Скажи на иврите").fetchSemanticsNodes().isNotEmpty()) {
                    screenshot(scenario, prefix + "06-oral-recall")
                    recallCaptured = true
                }
                if (recognitionCaptured && recallCaptured) break
                compose.onNodeWithText("Пропустить").performScrollTo().performClick()
            }
            assertTrue("Both real assessment modes must be rendered", recognitionCaptured && recallCaptured)
            compose.onNode(hasText("Прогресс") and isSelectable()).performClick()
            waitFor("Мой прогресс")
            screenshot(scenario, prefix + "09-progress")
            compose.onNodeWithContentDescription("Открыть изученные слова").performScrollTo().performClick()
            waitFor("Словарь иврита")
            waitFor("яблоко")
            screenshot(scenario, prefix + "07-dictionary")
            compose.onNodeWithText("яблоко").performScrollTo().performClick()
            waitFor("Пример")
            screenshot(scenario, prefix + "08-word-detail")
            compose.onNode(hasText("Настройки") and isSelectable()).performClick()
            waitFor("Звук и озвучка")
            compose.onNodeWithText("Светлая").assertDoesNotExist()
            screenshot(scenario, prefix + "10-settings")
        }
    }

    @Test fun actualCategoryStudyShowsTranslationsAndSwipesBothWays() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        assertTrue(prefs.edit().clear().putBoolean("placement_complete", true).putInt("placement_band", 2)
            .putString("study_queue_verbs_daily", "he-094,he-093").commit())
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor("Самостоятельное обучение по категориям")
            compose.onNodeWithText("Самостоятельное обучение по категориям").performScrollTo().performClick()
            waitFor("Категории слов")
            val catalog = (com.jancoo.hebrewlearning.data.CatalogRepository(context.assets::open, true)
                .load() as com.jancoo.hebrewlearning.data.CatalogState.Ready).catalog
            val title = catalog.categories.single { it.id == "verbs_daily" }.title
            compose.onNodeWithText(title).performScrollTo().performClick()
            waitFor("учиться; изучать")
            compose.onNodeWithTag("root-family-card").assertExists()
            compose.onNodeWithText("Показать перевод").assertDoesNotExist()
            compose.onNodeWithText("Следующее слово").assertDoesNotExist()
            compose.onNodeWithTag("study-swipe-card").performScrollTo()
            screenshot(scenario, "HEB-09A-category-revealed")
            compose.onNodeWithTag("study-swipe-card").performTouchInput { swipeRight() }
            assertEquals(0, prefs.getInt("study_pos_verbs_daily", 0))
            compose.onNodeWithTag("study-swipe-card").performTouchInput { swipeUp() }
            assertEquals(0, prefs.getInt("study_pos_verbs_daily", 0))
            compose.onNodeWithTag("study-swipe-card").performScrollTo().performTouchInput { swipeLeft() }
            waitFor("Слово 2 из 2")
            waitFor("работать")
            assertEquals(1, prefs.getInt("study_pos_verbs_daily", 0))
            val firstViewedAt = prefs.getLong("viewed_he-094", -1L)
            assertTrue(firstViewedAt >= 0)
            assertFalse(prefs.contains("study_reveal_verbs_daily"))
            compose.onNodeWithTag("study-swipe-card").performScrollTo().performTouchInput { swipeRight() }
            waitFor("Слово 1 из 2")
            waitFor("учиться; изучать")
            assertEquals(0, prefs.getInt("study_pos_verbs_daily", -1))
            assertEquals(firstViewedAt, prefs.getLong("viewed_he-094", -1L))
            assertFalse(prefs.contains("viewed_he-093"))
            compose.onNodeWithTag("study-swipe-card").performScrollTo().performTouchInput { swipeLeft() }
            waitFor("Слово 2 из 2")
            compose.onNodeWithTag("study-swipe-card").performScrollTo().performTouchInput { swipeLeft() }
            waitFor("Занятие завершено")
            assertEquals(2, prefs.getInt("study_pos_verbs_daily", -1))
            compose.onNodeWithText("Назад").assertIsDisplayed()
        }
    }

    @Test fun actualDarkPersonalLessonFlow() = capturePersonal(2, "")

    private fun capturePersonal(theme: Int, prefix: String) {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        val session = java.util.UUID.randomUUID().toString()
        // Fixed persisted queue isolates UI and saving from planner randomness; the separate
        // navigation regression starts a real generated lesson and checks resume.
        assertTrue(prefs.edit().clear().putBoolean("placement_complete", true).putInt("placement_band", 1)
            .putInt("theme", theme).putString("personal_queue_v1", "he-196:INTRO,he-196:FORWARD,he-196:REVERSE")
            .putString("personal_session_v1", session).putInt("personal_cursor_v1", 0).commit())
        val catalog = (com.jancoo.hebrewlearning.data.CatalogRepository {
            context.assets.open(it)
        }.load() as com.jancoo.hebrewlearning.data.CatalogState.Ready).catalog
        val word = catalog.entries.first { it.id == "he-196" }
        val forward = RecognitionBank.questions(catalog.entries).getValue(word.id)
        val reverse = RecognitionBank.reverseQuestions(catalog.entries).getValue(word.id)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.waitUntil(30_000) {
                compose.onAllNodes(hasTestTag("journey-start") and isEnabled()).fetchSemanticsNodes().size == 1
            }
            compose.onNodeWithTag("journey-start").performScrollTo().performClick()
            waitFor("Новое слово")
            compose.onNodeWithText(word.translation).assertExists()
            screenshot(scenario, prefix + "11-personal-intro")
            compose.onNodeWithTag("study-swipe-card").performScrollTo().performTouchInput { swipeLeft() }
            waitFor("Выбери перевод")
            screenshot(scenario, prefix + "12-personal-forward")
            compose.onNode(hasText(forward.options[forward.correct]) and isSelectable()).performScrollTo().performClick()
            waitFor("Выбери слово на иврите")
            screenshot(scenario, prefix + "13-personal-reverse")
            compose.onNode(hasText(reverse.options[(reverse.correct + 1) % 3]) and isSelectable()).performScrollTo().performClick()
            waitFor("Занятие завершено")
            waitFor("Вернуться к обучению")
            screenshot(scenario, prefix + "14-personal-summary")
            val evidence = com.jancoo.hebrewlearning.adaptive.ProgressStore(context).readSession(session)
            assertEquals(2, evidence.size)
            assertEquals(com.jancoo.hebrewlearning.adaptive.Outcome.CORRECT, evidence[0].outcome)
            assertEquals(com.jancoo.hebrewlearning.adaptive.Outcome.INCORRECT, evidence[1].outcome)
            assertEquals(com.jancoo.hebrewlearning.adaptive.Prompt.REVERSE_CHOICE, evidence[1].prompt)
            assertEquals(3, prefs.getInt("personal_cursor_v1", 0))
            compose.onNodeWithText("Вернуться к обучению").performScrollTo().performClick()
            compose.waitUntil(30_000) { compose.onAllNodesWithTag("journey-start").fetchSemanticsNodes().size == 1 }
            assertFalse(prefs.contains("personal_queue_v1"))
        }
    }
}
