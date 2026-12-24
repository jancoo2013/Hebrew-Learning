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
        assertTrue(prefs.edit().clear().putInt("theme", theme).commit())
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor("Добро пожаловать!")
            compose.onNodeWithText("Введите своё имя").assertDoesNotExist()
            compose.onNodeWithText("Имя (необязательно)").assertDoesNotExist()
            screenshot(scenario, prefix + "01-welcome")
            compose.onNodeWithText("Начать").performScrollTo().performClick()
            waitFor("Как долго ты изучаешь иврит?")
            PlacementCalibration.experienceLabels.forEach { compose.onNodeWithText(it).assertExists() }
            listOf("Алеф", "Бет", "Гимель", "Далет", "Хе", "Вав").forEach { compose.onNodeWithText(it).assertDoesNotExist() }
            screenshot(scenario, prefix + "02-placement")
            assertTrue(prefs.getBoolean("welcome_complete", false))
            assertFalse(prefs.contains("learner_name"))
            assertFalse(prefs.getBoolean("placement_complete", false))
            compose.onNodeWithText(PlacementCalibration.experienceLabels[1]).performScrollTo().performClick()
            compose.onNodeWithText("Начать проверку").performScrollTo().performClick()
            waitFor("Выбери перевод")
            screenshot(scenario, prefix + "02a-placement-question")
        }
    }

    @Test fun actualHomeLearningProgressDictionarySettingsScreens() = captureMainScreens(2, "")

    private fun captureMainScreens(theme: Int, prefix: String) {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        assertTrue(prefs.edit().clear().putBoolean("placement_complete", true).putBoolean("placement_v3_complete", true).putInt("placement_band", 2).putInt("placement_level", 2)
            .putInt("theme", theme).putLong("viewed_he-196", 1L)
            .putString(COURSE_PREF, CourseCodec.encode(CourseState(
                learned = listOf("he-196", "he-001"), pending = listOf("he-196", "he-001")))).commit())
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.waitUntil(30_000) {
                compose.onAllNodes(hasTestTag("journey-start") and isEnabled()).fetchSemanticsNodes().size == 1
            }
            compose.waitUntil(30_000) {
                compose.onAllNodes(hasTestTag("journey-start") and isEnabled()).fetchSemanticsNodes().size == 1
            }
            compose.onAllNodes(hasTestTag("journey-start") and hasText("Начать обучение")).assertCountEquals(1)
            compose.onNodeWithTag("journey-start").assertIsEnabled()
            compose.onNodeWithTag("layered-home-progress").assertIsDisplayed()
            screenshot(scenario, prefix + "03-home")
            val start = compose.onNodeWithTag("journey-start")
            start.performTouchInput { down(center) }
            compose.mainClock.advanceTimeBy(200)
            compose.waitUntil(5_000) { compose.onAllNodes(hasTestTag("journey-start") and SemanticsMatcher.expectValue(ActionPressedKey, true)).fetchSemanticsNodes().size == 1 }
            screenshot(scenario, prefix + "03b-home-pressed")
            start.performTouchInput { cancel() }
            start.assert(SemanticsMatcher.expectValue(ActionPressedKey, false))
            compose.onNodeWithContentDescription("Ручная регулировка сложности").assertIsDisplayed().performClick()
            compose.onNodeWithContentDescription("Повысить сложность на один уровень").assertIsDisplayed().performClick()
            compose.waitUntil(30_000) { prefs.getInt("difficulty_current", 0) == 3 }
            // The home scale remains composed behind the dialog. Assert the
            // wheel inside the dialog separately, then the updated home scale.
            val dialogBand = hasContentDescription("Сложность 3 из 6") and hasAnyAncestor(isDialog())
            compose.waitUntil(30_000) { compose.onAllNodes(dialogBand).fetchSemanticsNodes().size == 1 }
            compose.onNode(dialogBand).assertIsDisplayed()
            compose.onNodeWithText("Готово").assertIsEnabled().performClick()
            compose.onNodeWithText("3 из 6").assertIsDisplayed()
            compose.onNodeWithContentDescription("Прогресс до следующей главы").assertExists()
            compose.onNodeWithText("Самостоятельное обучение по категориям").performScrollTo().performClick()
            waitFor("Категории слов")
            compose.onNodeWithText("Еда и напитки").performScrollTo()
            screenshot(scenario, prefix + "03a-categories")
            compose.onNodeWithText("Еда и напитки").performClick()
            compose.waitUntil(30_000) { compose.onAllNodesWithTag("study-swipe-card").fetchSemanticsNodes().size == 1 }
            compose.onNodeWithText("Показать перевод").assertDoesNotExist()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("learning-card-art-loading").fetchSemanticsNodes().isEmpty() }
            screenshot(scenario, prefix + "04-learning")
            compose.onNodeWithText("Назад").performClick()
            compose.waitUntil(30_000) {
                compose.onAllNodes(hasTestTag("journey-start") and isEnabled()).fetchSemanticsNodes().size == 1
            }
            compose.onNodeWithText("Проверка").performClick()
            waitFor("ВОПРОС 01 / 02")
            compose.onNodeWithContentDescription("Повысить сложность на один уровень").assertIsDisplayed()
            compose.onNodeWithContentDescription("Понизить сложность на один уровень").assertIsDisplayed()
            var recognitionCaptured = false
            var recallCaptured = false
            for (i in 1..2) {
                waitFor("ВОПРОС 0" + i + " / 02")
                compose.waitUntil(30_000) {
                    compose.onAllNodesWithText("Выбери перевод").fetchSemanticsNodes().isNotEmpty() ||
                        compose.onAllNodesWithText("Скажи на иврите").fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNodeWithText("ВОПРОС 0" + i + " / 02").performScrollTo()
                if (!recognitionCaptured &&
                    compose.onAllNodesWithText("Выбери перевод").fetchSemanticsNodes().isNotEmpty()) {
                    compose.onNodeWithTag("layered-question-prompt").assertIsDisplayed()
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
            compose.onNode(hasText("Уроки") and isSelectable()).performClick()
            waitFor("Мои уроки")
            screenshot(scenario, prefix + "09-progress")
            compose.onNodeWithText("Статистика обучения").performScrollTo().performClick()
            compose.onNodeWithText("Статистика обучения").performScrollTo()
            screenshot(scenario, prefix + "09a-progress-details")
            compose.onNode(hasText("Словарь") and isSelectable()).performClick()
            waitFor("Словарь иврита")
            waitFor("яблоко")
            screenshot(scenario, prefix + "07-dictionary")
            compose.onNodeWithText("яблоко").performScrollTo().performClick()
            waitFor("Пример")
            compose.onNodeWithTag("dictionary-pronounce").assertExists().assertIsEnabled()
            compose.onNodeWithText("Озвучивание образца пока недоступно.").assertDoesNotExist()
            screenshot(scenario, prefix + "08-word-detail")
            compose.onNode(hasText("Главная") and isSelectable()).performClick()
            waitFor("Мой путь в иврите")
            compose.onNodeWithContentDescription("Настройки").performScrollTo().performClick()
            waitFor("Звук и озвучка")
            compose.onNodeWithText("Начальная проверка словаря").assertExists()
            compose.onNodeWithText("Свободное распознавание речи").assertExists()
            compose.onNodeWithText("Светлая").assertDoesNotExist()
            screenshot(scenario, prefix + "10-settings")
            compose.onNodeWithText("Свободное распознавание речи").performScrollTo().performClick()
            waitFor("Свободное распознавание речи")
            screenshot(scenario, prefix + "10a-speech-diagnostics")
        }
    }

    @Test fun actualCategoryStudyShowsTranslationsAndSwipesBothWays() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        assertTrue(prefs.edit().clear().putBoolean("placement_complete", true).putInt("placement_band", 2)
            .putString(COURSE_PREF, CourseCodec.encode(CourseState(lessons = mapOf(
                "verbs_daily" to CourseLesson(listOf("he-094", "he-093")))))).commit())
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor("Самостоятельное обучение по категориям")
            compose.onNodeWithText("Самостоятельное обучение по категориям").performScrollTo().performClick()
            waitFor("Категории слов")
            val catalog = (com.jancoo.hebrewlearning.data.CatalogRepository(context.assets::open, true)
                .load() as com.jancoo.hebrewlearning.data.CatalogState.Ready).catalog
            val title = catalog.categories.single { it.id == "verbs_daily" }.title
            compose.onNodeWithText(title).performScrollTo().performClick()
            waitFor("учиться; изучать")
            compose.onNodeWithTag("study-pronounce").assertExists()
            compose.onNodeWithText("Озвучить").assertExists()
            compose.onNodeWithText("Записать").assertDoesNotExist()
            compose.onNodeWithText("Прослушать запись").assertDoesNotExist()
            compose.onNodeWithTag("root-family-card").assertExists()
            compose.onNodeWithText("Показать перевод").assertDoesNotExist()
            compose.onNodeWithText("Следующее слово").assertDoesNotExist()
            compose.onNodeWithTag("study-swipe-card").performScrollTo()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("learning-card-art").fetchSemanticsNodes().size == 1 }
            screenshot(scenario, "HEB-09A-category-revealed")
            compose.onNodeWithTag("study-swipe-card").performTouchInput {
                swipe(center, center.copy(x = center.x - 24f), durationMillis = 200)
            }
            assertEquals(0, CourseCodec.decode(requireNotNull(prefs.getString(COURSE_PREF, null))).lessons.getValue("verbs_daily").cursor)
            compose.onNodeWithTag("study-swipe-card").performTouchInput { swipeRight() }
            assertEquals(0, CourseCodec.decode(requireNotNull(prefs.getString(COURSE_PREF, null))).lessons.getValue("verbs_daily").cursor)
            compose.onNodeWithTag("study-swipe-card").performTouchInput { swipeUp() }
            assertEquals(0, CourseCodec.decode(requireNotNull(prefs.getString(COURSE_PREF, null))).lessons.getValue("verbs_daily").cursor)
            compose.onNodeWithTag("study-swipe-card").performScrollTo().performTouchInput { swipeLeft() }
            waitFor("Слово 2 из 2")
            waitFor("работать")
            assertEquals(1, CourseCodec.decode(requireNotNull(prefs.getString(COURSE_PREF, null))).lessons.getValue("verbs_daily").cursor)
            val firstViewedAt = prefs.getLong("viewed_he-094", -1L)
            assertTrue(firstViewedAt >= 0)
            assertFalse(prefs.contains("study_reveal_verbs_daily"))
            compose.onNodeWithTag("study-swipe-card").performScrollTo().performTouchInput { swipeRight() }
            waitFor("Слово 1 из 2")
            waitFor("учиться; изучать")
            assertEquals(0, CourseCodec.decode(requireNotNull(prefs.getString(COURSE_PREF, null))).lessons.getValue("verbs_daily").cursor)
            assertEquals(firstViewedAt, prefs.getLong("viewed_he-094", -1L))
            assertFalse(prefs.contains("viewed_he-093"))
            compose.onNodeWithTag("study-swipe-card").performScrollTo().performTouchInput { swipeLeft() }
            waitFor("Слово 2 из 2")
            compose.onNodeWithTag("study-swipe-card").performScrollTo().performTouchInput { swipeLeft() }
            waitFor("Урок завершён")
            assertEquals(2, CourseCodec.decode(requireNotNull(prefs.getString(COURSE_PREF, null))).lessons.getValue("verbs_daily").cursor)
            compose.onNodeWithText("Назад").assertIsDisplayed()
        }
    }

    @Test fun actualDarkPersonalLessonFlow() = capturePersonal(2, "")

    private fun capturePersonal(theme: Int, prefix: String) {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        val catalog = (com.jancoo.hebrewlearning.data.CatalogRepository({ context.assets.open(it) }, true)
            .load() as com.jancoo.hebrewlearning.data.CatalogState.Ready).catalog
        val eligible = requireNotNull(catalog.rootRuntime).curriculum.eligibleIds
        val cards = (listOf("he-196") + catalog.entries.map { it.id }).distinct()
            .filter { it in eligible && hasLearningCard(it) }.take(5)
        assertEquals(5, cards.size)
        val initial = CourseState(lessons = mapOf(PERSONAL_COURSE to CourseLesson(cards)))
        assertTrue(prefs.edit().clear().putBoolean("placement_complete", true).putInt("placement_band", 1)
            .putInt("theme", theme).putString(COURSE_PREF, CourseCodec.encode(initial)).commit())
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.waitUntil(30_000) {
                compose.onAllNodes(hasTestTag("journey-start") and isEnabled()).fetchSemanticsNodes().size == 1
            }
            compose.onNodeWithTag("journey-start").performScrollTo().performClick()
            waitFor("Новое слово")
            val word = catalog.entries.first { it.id == cards.first() }
            compose.onNodeWithText(word.translation).assertExists()
            if (!isTextOnlyLearningCard(word.id)) compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("learning-card-art").fetchSemanticsNodes().size == 1
            }
            compose.onNodeWithTag("study-pronounce").assertExists()
            compose.onNodeWithText("Озвучить").assertExists()
            compose.onNodeWithText("Записать").assertDoesNotExist()
            compose.onNodeWithText("Прослушать запись").assertDoesNotExist()
            screenshot(scenario, prefix + "11-personal-intro")
            val pronounce = compose.onNodeWithTag("study-pronounce").performScrollTo()
            val buttonWidth = pronounce.fetchSemanticsNode().boundsInRoot.width
            val studyWidth = compose.onNodeWithTag("course-study-screen").fetchSemanticsNode().boundsInRoot.width
            assertTrue("Pronunciation button should occupy less than half the study width", buttonWidth > 0f && buttonWidth < studyWidth / 2)
            screenshot(scenario, prefix + "11a-compact-pronunciation")
            pronounce.performClick()
            assertEquals(0, CourseCodec.decode(requireNotNull(prefs.getString(COURSE_PREF, null))).lessons.getValue(PERSONAL_COURSE).cursor)
            repeat(5) { i ->
                compose.onNodeWithTag("study-swipe-card").performScrollTo().performTouchInput { swipeLeft() }
                compose.waitUntil(30_000) {
                    CourseCodec.decode(requireNotNull(prefs.getString(COURSE_PREF, null))).lessons.getValue(PERSONAL_COURSE).cursor == i + 1
                }
            }
            waitFor("Урок завершён")
            screenshot(scenario, prefix + "14-personal-summary")
            compose.onNodeWithText("Проверка знаний").performScrollTo().performClick()
            waitFor("ВОПРОС 01 / 05")
            screenshot(scenario, prefix + "12-personal-forward")
            repeat(5) { i ->
                waitFor("Пропустить")
                compose.onNodeWithText("Пропустить").performScrollTo().performClick()
                compose.waitUntil(30_000) { CourseCodec.decode(requireNotNull(prefs.getString(COURSE_PREF, null))).quiz?.cursor == i + 1 }
            }
            waitFor("Проверка завершена")
            screenshot(scenario, prefix + "15-assessment-summary")
            val quiz = requireNotNull(CourseCodec.decode(requireNotNull(prefs.getString(COURSE_PREF, null))).quiz)
            assertEquals(cards, quiz.ids)
            val evidence = com.jancoo.hebrewlearning.adaptive.ProgressStore(context).readSession(quiz.session)
            assertEquals(cards, evidence.map { it.wordId })
        }
    }
    @Test fun approvedWritingCardUsesNewGradientAndUnstudiedRelatives() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        val ids = listOf("he-096", "he-067", "he-154", "he-413", "he-414")
        val state = CourseState(lessons = mapOf(PERSONAL_COURSE to CourseLesson(ids)))
        assertTrue(prefs.edit().clear().putBoolean("placement_complete", true).putInt("placement_band", 2)
            .putString(COURSE_PREF, CourseCodec.encode(state)).commit())
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.waitUntil(30_000) {
                compose.onAllNodes(hasTestTag("journey-start") and isEnabled()).fetchSemanticsNodes().size == 1
            }
            compose.onNodeWithTag("journey-start").performScrollTo().performClick()
            waitFor("писать")
            waitFor("כתובת")
            waitFor("כתבה")
            compose.onNodeWithTag("study-pronounce").assertIsEnabled()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("learning-card-art").fetchSemanticsNodes().size == 1 }
            compose.onNodeWithTag("layered-learning-anchor").assertExists()
            screenshot(scenario, "HEB-approved-writing-gradient")
            compose.onNodeWithTag("study-swipe-card").performScrollTo().performTouchInput { swipeLeft() }
            waitFor("приходить")
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("learning-card-art").fetchSemanticsNodes().size == 1 }
            val left = compose.onNodeWithTag("related-word-he-530").performScrollTo().assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val right = compose.onNodeWithTag("related-word-form-he-067-1").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue("Related tiles have matching row heights", kotlin.math.abs(left.height - right.height) <= 1f)
            assertTrue("Related tiles share bottom edge", kotlin.math.abs(left.bottom - right.bottom) <= 1f)
            screenshot(scenario, "HEB-coming-equal-related-tiles")
            compose.onNodeWithTag("study-swipe-card").performScrollTo().performTouchInput { swipeLeft() }
            waitFor("комната")
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("learning-card-art").fetchSemanticsNodes().size == 1 }
            compose.onNodeWithTag("study-pronounce").assertExists()
            screenshot(scenario, "HEB-room-unclipped-shadow")
        }
    }

}
