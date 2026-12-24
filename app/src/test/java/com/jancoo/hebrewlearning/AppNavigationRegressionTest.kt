package com.jancoo.hebrewlearning

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import com.jancoo.hebrewlearning.adaptive.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppNavigationRegressionTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Before fun isolateLearningHistory() {
        // Each Robolectric application owns its own database helper and history.
        // Do not open a second database or delete tables to manufacture an empty fixture.
        val context = RuntimeEnvironment.getApplication()
        assertTrue("Expected isolated application history", ProgressStore(context).read().isEmpty())
    }

    private fun waitForEnabledStart() {
        try {
            compose.waitUntil(30_000) {
                compose.onAllNodes(hasTestTag("journey-start") and isEnabled()).fetchSemanticsNodes().size == 1
            }
        } catch (e: Exception) {
            throw AssertionError("Personal learning action did not become ready\n" + compose.onRoot().printToString(), e)
        }
        compose.onNodeWithTag("journey-start").performScrollTo().assertIsEnabled()
    }

    private fun course(prefs: android.content.SharedPreferences): CourseState =
        CourseCodec.decode(requireNotNull(prefs.getString(COURSE_PREF, null)))

    private fun waitForCourse() {
        compose.waitUntil(30_000) { compose.onAllNodesWithTag("study-swipe-card").fetchSemanticsNodes().size == 1 }
        compose.onNodeWithTag("course-study-screen").assertExists()
        compose.onNodeWithTag("course-check-screen").assertDoesNotExist()
    }

    private fun nextCard() {
        compose.onNodeWithTag("study-swipe-card").performScrollTo().performTouchInput { swipeLeft() }
    }

    @Test fun beginnerPlacementSkipsQuizAndOpensFiveNewWordsImmediately() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        assertTrue(prefs.edit().clear().putBoolean("welcome_complete", true).commit())
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(30_000) { compose.onAllNodesWithText("Совсем не изучаю").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Совсем не изучаю").performScrollTo().performClick()
            compose.onNodeWithText("Начать обучение").performScrollTo().performClick()
            waitForCourse()
            compose.onNodeWithText("Результат начальной проверки").assertDoesNotExist()
            compose.onNodeWithText("Начальная проверка").assertDoesNotExist()
            val state = course(prefs)
            val lesson = state.lessons.getValue(PERSONAL_COURSE)
            assertEquals(5, lesson.ids.size)
            assertEquals(0, lesson.cursor)
            assertTrue(state.pending.isEmpty())
            assertNull(state.quiz)
            assertEquals(0, prefs.getInt("placement_level", -1))
            assertEquals(0, prefs.getInt("placement_answered", -1))
            assertTrue(ProgressStore(context).read().isEmpty())
        }
    }

    @Test fun threeLessonsAtHigherLevelNeverForceQuizAndCheckExactlyFifteenLearnedWords() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        assertTrue(prefs.edit().clear().putBoolean("placement_complete", true)
            .putInt("placement_band", 3).putInt("placement_level", 3).putInt("difficulty_current", 3).commit())
        val store = ProgressStore(context)
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForEnabledStart()
            compose.onNodeWithTag("journey-start").performClick()
            val learned = mutableListOf<String>()
            repeat(3) { lessonNumber ->
                waitForCourse()
                val lesson = course(prefs).lessons.getValue(PERSONAL_COURSE)
                assertEquals(5, lesson.ids.size)
                assertEquals(0, lesson.cursor)
                assertTrue(lesson.ids.none { it in learned })
                repeat(5) {
                    nextCard()
                    val expected = it + 1
                    compose.waitUntil(30_000) { course(prefs).lessons.getValue(PERSONAL_COURSE).cursor == expected }
                }
                learned += lesson.ids
                compose.onNodeWithText("Урок завершён").assertExists()
                compose.onNodeWithText("Проверка знаний").assertExists()
                compose.onNodeWithText("Следующий урок").assertExists()
                compose.onNodeWithTag("course-check-screen").assertDoesNotExist()
                assertEquals(learned, course(prefs).pending)
                assertTrue(store.read().isEmpty())
                if (lessonNumber < 2) compose.onNodeWithText("Следующий урок").performScrollTo().performClick()
            }
            assertEquals(15, learned.distinct().size)
            compose.onNodeWithText("Проверка знаний").performScrollTo().performClick()
            compose.waitUntil(30_000) { course(prefs).quiz?.ids?.size == 15 }
            val quiz = requireNotNull(course(prefs).quiz)
            assertEquals(learned, quiz.ids)
            repeat(15) { i ->
                compose.waitUntil(30_000) { compose.onAllNodesWithText("Пропустить").fetchSemanticsNodes().size == 1 }
                compose.onNodeWithText("Пропустить").performScrollTo().performClick()
                compose.waitUntil(30_000) { course(prefs).quiz?.cursor == i + 1 }
            }
            // The last cursor is persisted before asynchronous difficulty and story refresh.
            // Wait for the real completion UI, then assert the same exact saved evidence.
            compose.waitUntil(30_000) {
                compose.onAllNodesWithText("Проверка завершена").fetchSemanticsNodes().size == 1
            }
            compose.onNodeWithText("Проверка завершена").assertExists()
            assertEquals(learned, store.readSession(quiz.session).map { it.wordId })
            assertTrue(course(prefs).pending.isEmpty())
        }
    }

    @Test fun oldMixedQueueDoesNotForceReviewAndExistingHistorySurvivesBack() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        val oldQueue = "he-001:FORWARD,he-002:INTRO"
        val oldSession = java.util.UUID.randomUUID().toString()
        assertTrue(prefs.edit().clear().putBoolean("placement_complete", true)
            .putInt("placement_band", 1).putLong("viewed_he-001", 0L)
            .putString("personal_queue_v1", oldQueue).putString("personal_session_v1", oldSession)
            .putInt("personal_cursor_v1", 0).commit())
        val store = ProgressStore(context)
        store.appendOnce(oldSession + "-history", Evidence("he-001", Skill.RECOGNITION, Prompt.TEXT_CHOICE, 1, Outcome.CORRECT))
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForEnabledStart()
            compose.onNodeWithTag("journey-start").performClick()
            waitForCourse()
            val initial = course(prefs).lessons.getValue(PERSONAL_COURSE)
            assertEquals(5, initial.ids.size)
            assertFalse("he-001" in initial.ids)
            nextCard()
            compose.waitUntil(30_000) { course(prefs).lessons.getValue(PERSONAL_COURSE).cursor == 1 }
            compose.onNodeWithText("Назад").performClick()
            waitForEnabledStart()
            compose.onNodeWithTag("journey-start").performClick()
            waitForCourse()
            assertEquals(initial.copy(cursor = 1), course(prefs).lessons.getValue(PERSONAL_COURSE))
            compose.onNodeWithTag("study-swipe-card").performScrollTo().performTouchInput { swipeRight() }
            compose.waitUntil(30_000) { course(prefs).lessons.getValue(PERSONAL_COURSE).cursor == 0 }
            assertTrue(course(prefs).pending.isEmpty())
            assertEquals(oldQueue, prefs.getString("personal_queue_v1", null))
            assertEquals(oldSession, prefs.getString("personal_session_v1", null))
            assertEquals(1, store.read().size)
        }
    }

    @Test fun progressUsesActualHistoryDictionaryFiltersAndThemeSurviveNavigation() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        prefs.edit().clear().putBoolean("placement_complete", true).putInt("placement_band", 2).putInt("placement_level", 2)
            .putLong("viewed_he-001", 1L).putInt("theme", 1).commit()
        val store = ProgressStore(context)
        store.appendOnce("nav-test-1", Evidence("he-001", Skill.RECOGNITION, Prompt.TEXT_CHOICE, 1, Outcome.CORRECT))
        store.appendOnce("nav-test-2", Evidence("he-001", Skill.RECOGNITION, Prompt.TEXT_CHOICE, 600001, Outcome.CORRECT))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.waitUntil(30_000) { compose.onAllNodes(hasTestTag("journey-start") and isEnabled()).fetchSemanticsNodes().size == 1 }
            compose.onNodeWithText("Мой путь в иврите").assertExists()
            compose.onNodeWithText("2 из 6").assertExists()
            compose.onNodeWithContentDescription("Прогресс до следующей главы").assertExists()
            compose.onNodeWithTag("journey-start").assertExists()
            compose.onNodeWithText("Самостоятельное обучение по категориям").performScrollTo().performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Категории слов").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Категории слов").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Текущий этап: Слова").assertDoesNotExist()
            compose.onAllNodes(hasText("Прогресс") and isSelectable()).assertCountEquals(0)
            compose.onAllNodes(hasText("Настройки") and isSelectable()).assertCountEquals(0)
            compose.onNode(hasText("Уроки") and isSelectable()).performClick()
            compose.waitUntil(30_000) { compose.onAllNodesWithText("Мои уроки").fetchSemanticsNodes().isNotEmpty() }
            (1..3).forEach { compose.onNodeWithText("Уровень " + it).assertExists() }
            compose.onNodeWithText("Статистика обучения").performScrollTo().performClick()
            compose.onNodeWithText("Проверено переводом: 1 из 680 слов").performScrollTo().assertIsDisplayed()
            compose.onNode(hasText("Словарь") and isSelectable()).performClick()
            compose.waitUntil(30_000) { compose.onAllNodesWithText("Словарь иврита").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Изученные (1)").assertExists()
            compose.onNodeWithText("Все (680)").performClick()
            compose.onNodeWithText("Все (680)").assertIsSelected()
            compose.onNode(hasSetTextAction()).performTextInput("дом")
            compose.onNodeWithText("Все (680)").assertIsSelected()
            compose.onNode(hasText("Главная") and isSelectable()).performClick()
            waitForEnabledStart()
            compose.onNodeWithContentDescription("Настройки").performScrollTo().performClick()
            compose.onNodeWithText("Звук и озвучка").assertExists()
            compose.onNodeWithText("Светлая").assertDoesNotExist()
            compose.onNodeWithText("Тёмная").assertDoesNotExist()
            compose.onNodeWithText("Системная").assertDoesNotExist()
            compose.runOnIdle { assertEquals(2, prefs.getInt("theme", 0)) }
            compose.onNode(hasText("Главная") and isSelectable()).performClick()
            compose.waitUntil(30_000) { compose.onAllNodes(hasTestTag("journey-start") and isEnabled()).fetchSemanticsNodes().size == 1 }
            assertEquals(2, store.read().size)
        }
    }

    @Test fun mapResumesExactHistoryAndStartsNewLevelLessonWithoutRenumbering() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        val catalog = (com.jancoo.hebrewlearning.data.CatalogRepository(context.assets::open, true)
            .load() as com.jancoo.hebrewlearning.data.CatalogState.Ready).catalog
        val first = "he-001"
        val completed = CompletedCourseLesson(PERSONAL_COURSE, listOf(first))
        val original = CourseState(learned = listOf(first), completedLessons = listOf(completed))
        assertTrue(prefs.edit().clear().putBoolean("placement_complete", true)
            .putInt("placement_band", 1).putString(COURSE_PREF, CourseCodec.encode(original)).commit())
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForEnabledStart()
            compose.onNode(hasText("Уроки") and isSelectable()).performClick()
            compose.waitUntil(30_000) { compose.onAllNodesWithText("Мои уроки").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Урок 01").performScrollTo().performClick()
            compose.waitUntil(30_000) { compose.onAllNodesWithTag("study-swipe-card").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("дом").assertExists()
            compose.onNodeWithText("К списку уроков").performScrollTo().performClick()
            compose.waitUntil(30_000) { compose.onAllNodesWithText("Мои уроки").fetchSemanticsNodes().isNotEmpty() }
            assertEquals(original, course(prefs))
            compose.onNodeWithText("Следующий урок").performScrollTo().performClick()
            waitForCourse()
            val saved = course(prefs)
            val active = saved.lessons.getValue(courseLevelScope(1))
            assertEquals(5, active.ids.size)
            assertFalse(first in active.ids)
            assertTrue(active.ids.all { courseLevelForBand(catalog.difficultyBands.getValue(it)) == 1 })
            assertEquals(original.completedLessons, saved.archivedLessons())
            assertEquals(original.learned, saved.learned)
            compose.onNodeWithText("Назад").performClick()
            compose.waitUntil(30_000) { compose.onAllNodesWithText("Текущий урок").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Текущий урок").performScrollTo().performClick()
            waitForCourse()
            assertEquals(active, course(prefs).lessons.getValue(courseLevelScope(1)))
        }
    }

    @Test fun failedCheckCanReviewMistakesAndArchivedLessonsWithoutChangingEvidenceOrCourse() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        val ids = listOf("he-001", "he-067")
        val session = java.util.UUID.randomUUID().toString()
        val initial = CourseState(learned = ids,
            lessons = mapOf(PERSONAL_COURSE to CourseLesson(ids, 2)),
            quiz = CourseQuiz(ids, session, cursor = 2, correct = 1),
            completedLessons = listOf(CompletedCourseLesson(PERSONAL_COURSE, ids)))
        assertTrue(prefs.edit().clear().putBoolean("placement_complete", true)
            .putInt("placement_band", 2).putString(COURSE_PREF, CourseCodec.encode(initial)).commit())
        val store = ProgressStore(context)
        assertTrue(store.appendOnce(session+"-0", Evidence(ids[0], Skill.RECOGNITION, Prompt.TEXT_CHOICE, 1, Outcome.CORRECT)))
        assertTrue(store.appendOnce(session+"-1", Evidence(ids[1], Skill.RECOGNITION, Prompt.TEXT_CHOICE, 2, Outcome.INCORRECT)))
        val before = store.read()
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForEnabledStart()
            compose.onNodeWithText("Проверка").performClick()
            compose.waitUntil(30_000) { compose.onAllNodesWithText("Повторить ошибки и пропуски").fetchSemanticsNodes().size == 1 }
            compose.onNodeWithText("Повторить ошибки и пропуски").performScrollTo().performClick()
            compose.onNodeWithTag("course-review-screen").assertExists()
            compose.onNodeWithText("приходить").assertExists()
            compose.onNodeWithText("К списку уроков").performScrollTo().performClick()
            compose.onNodeWithTag("review-group-1").performScrollTo().performClick()
            compose.onNodeWithText("дом").assertExists()
            compose.onNodeWithTag("study-swipe-card").performScrollTo().performTouchInput { swipeLeft() }
            compose.waitUntil(10_000) { compose.onAllNodesWithText("приходить").fetchSemanticsNodes().size == 1 }
            compose.onNodeWithText("К списку уроков").performScrollTo().performClick()
            compose.onNodeWithText("Назад к проверке").performScrollTo().performClick()
            compose.onNodeWithText("Проверка завершена").assertExists()
            assertEquals(initial, course(prefs))
            assertEquals(before, store.read())
        }
    }
}
