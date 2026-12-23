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

    private fun waitForStep(prefs: android.content.SharedPreferences, position: Int): LessonStep {
        val ready = hasTestTag("personal-lesson-error")
        try {
            compose.waitUntil(30_000) {
                if (compose.onAllNodes(ready).fetchSemanticsNodes().isNotEmpty()) return@waitUntil true
                val key = prefs.getString("personal_queue_v1", null)?.split(',')?.getOrNull(position)
                key != null && compose.onAllNodesWithTag("personal-step-" + key).fetchSemanticsNodes().size == 1
            }
        } catch (e: Throwable) {
            val tree = runCatching { compose.onRoot().printToString() }.getOrDefault("No composition")
            throw AssertionError("Lesson step " + position + " missing; queue=" +
                prefs.getString("personal_queue_v1", null) + "; cursor=" +
                prefs.getInt("personal_cursor_v1", -1) + "\n" + tree, e)
        }
        compose.onNodeWithTag("personal-lesson-screen").assertExists()
        compose.onNodeWithTag("personal-lesson-error").assertDoesNotExist()
        val key = requireNotNull(prefs.getString("personal_queue_v1", null)).split(',')[position]
        compose.onNodeWithTag("personal-step-" + key).assertExists()
        return LessonStep.fromKey(key)
    }

    @Test fun legacyPersonalLessonResumesAfterUpgradeAndBack() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        assertTrue(prefs.edit().clear().putBoolean("placement_complete", true)
            .putInt("placement_band", 1).putInt("theme", 1).commit())
        val store = ProgressStore(context)
        val catalog = (com.jancoo.hebrewlearning.data.CatalogRepository { context.assets.open(it) }
            .load() as com.jancoo.hebrewlearning.data.CatalogState.Ready).catalog
        val bank = RecognitionBank.questions(catalog.entries)
        val reverse = RecognitionBank.reverseQuestions(catalog.entries)
        val legacyPlan = listOf(LessonStep("he-001", LessonMode.INTRO),
            LessonStep("he-001", LessonMode.FORWARD))
        val legacySession = java.util.UUID.randomUUID().toString()
        assertTrue(prefs.edit().putString("personal_queue_v1", legacyPlan.joinToString(",") { it.key })
            .putString("personal_session_v1", legacySession).putInt("personal_cursor_v1", 0).commit())
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForEnabledStart()
            compose.onNodeWithTag("journey-start").performClick()
            val first = waitForStep(prefs, 0)
            val queue = requireNotNull(prefs.getString("personal_queue_v1", null))
            val session = requireNotNull(prefs.getString("personal_session_v1", null))
            val plan = queue.split(',').map { LessonStep.fromKey(it) }
            assertTrue(plan.size > 1)
            assertEquals(plan.size, plan.distinct().size)
            assertTrue(plan.map { it.wordId }.distinct().size <= 10)
            assertTrue(plan.all { it.wordId in bank })
            assertTrue(store.readSession(session).isEmpty())
            when (first.mode) {
                LessonMode.INTRO -> {
                    compose.onNodeWithText("Новое слово").assertExists()
                    compose.onNodeWithTag("study-swipe-card").performScrollTo().performTouchInput { swipeLeft() }
                }
                LessonMode.FORWARD, LessonMode.REVERSE -> {
                    val question = (if (first.mode == LessonMode.FORWARD) bank else reverse).getValue(first.wordId)
                    compose.onNode(hasText(question.options[question.correct]) and isSelectable())
                        .performScrollTo().performClick()
                }
                LessonMode.RECALL -> fail("Generated first step must introduce or review a word")
            }
            val next = waitForStep(prefs, 1)
            assertEquals(plan[1], next)
            assertEquals(1, prefs.getInt("personal_cursor_v1", 0))
            val evidence = store.readSession(session)
            if (first.mode == LessonMode.INTRO) {
                assertTrue(prefs.contains("viewed_" + first.wordId))
                assertTrue(evidence.isEmpty())
            } else {
                assertEquals(1, evidence.size)
                assertEquals(first.wordId, evidence.single().wordId)
                assertEquals(Outcome.CORRECT, evidence.single().outcome)
            }
            compose.onNodeWithText("Назад").performClick()
            waitForEnabledStart()
            compose.onNodeWithTag("journey-start").performClick()
            assertEquals(next, waitForStep(prefs, 1))
            assertEquals(queue, prefs.getString("personal_queue_v1", null))
            assertEquals(session, prefs.getString("personal_session_v1", null))
            assertEquals(1, prefs.getInt("personal_cursor_v1", 0))
            assertEquals(evidence, store.readSession(session))
            assertEquals(legacySession, session)
            assertFalse(prefs.contains("personal_queue_v2"))
        }
    }

    private fun waitForRootStep(prefs: android.content.SharedPreferences, runtime: RootRuntime,
                                position: Int): RootLessonStep {
        try {
            compose.waitUntil(30_000) {
                compose.onAllNodesWithTag("personal-lesson-error").fetchSemanticsNodes().isNotEmpty() ||
                    (prefs.getInt("personal_cursor_v2", -1) == position &&
                        compose.onAllNodesWithTag("personal-root-step-" + position).fetchSemanticsNodes().size == 1)
            }
        } catch (e: Exception) {
            val tree = runCatching { compose.onRoot().printToString() }.getOrDefault("No composition")
            throw AssertionError("V2 step " + position + " missing; queue=" +
                prefs.getString("personal_queue_v2", null) + "; cursor=" +
                prefs.getInt("personal_cursor_v2", -1) + "\n" + tree, e)
        }
        compose.onNodeWithTag("personal-lesson-error").assertDoesNotExist()
        compose.onNodeWithTag("personal-lesson-screen").assertExists()
        compose.onNodeWithTag("personal-root-step-" + position).assertExists()
        val encoded = requireNotNull(prefs.getString("personal_queue_v2", null))
        return requireNotNull(RootLessonQueueCodec.decode(encoded, runtime.curriculum)).steps[position]
    }

    @Test fun personalLessonStartsWithoutCategoryAndResumesAfterBack() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        assertTrue(prefs.edit().clear().putBoolean("placement_complete", true)
            .putInt("placement_band", 1).putInt("theme", 1).commit())
        val store = ProgressStore(context)
        val catalog = (com.jancoo.hebrewlearning.data.CatalogRepository({ context.assets.open(it) }, true)
            .load() as com.jancoo.hebrewlearning.data.CatalogState.Ready).catalog
        val runtime = requireNotNull(catalog.rootRuntime)
        assertFalse(prefs.contains("personal_queue_v1"))
        assertFalse(prefs.contains("personal_queue_v2"))
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForEnabledStart()
            compose.onNodeWithTag("journey-start").performClick()
            val first = waitForRootStep(prefs, runtime, 0)
            val queue = requireNotNull(prefs.getString("personal_queue_v2", null))
            val session = requireNotNull(prefs.getString("personal_session_v2", null))
            val plan = requireNotNull(RootLessonQueueCodec.decode(queue, runtime.curriculum))
            assertTrue(plan.validFor(runtime.curriculum))
            assertTrue(plan.steps.size > 1)
            assertTrue(plan.targetIds.size <= 10)
            assertTrue(plan.newIds.size in 1..5)
            assertTrue(store.readSession(session).isEmpty())
            assertTrue(first is RootLessonStep.Introduction)
            val intro = first as RootLessonStep.Introduction
            val viewedBefore = catalog.entries.filter { prefs.contains("viewed_" + it.id) }.map { it.id }.toSet()
            compose.onNodeWithText(if (intro.targetIds.size == 1) "Новое слово" else "Новые слова").assertExists()
            compose.onNodeWithTag("study-swipe-card").performScrollTo().performTouchInput { swipeLeft() }
            val next = waitForRootStep(prefs, runtime, 1)
            assertEquals(plan.steps[1], next)
            val viewedAfter = catalog.entries.filter { prefs.contains("viewed_" + it.id) }.map { it.id }.toSet()
            assertEquals(viewedBefore + intro.targetIds, viewedAfter)
            assertTrue(store.readSession(session).isEmpty())
            compose.onNodeWithText("Назад").performClick()
            waitForEnabledStart()
            compose.onNodeWithTag("journey-start").performClick()
            assertEquals(next, waitForRootStep(prefs, runtime, 1))
            assertEquals(queue, prefs.getString("personal_queue_v2", null))
            assertEquals(session, prefs.getString("personal_session_v2", null))
            assertEquals(1, prefs.getInt("personal_cursor_v2", -1))
            assertFalse(prefs.contains("personal_queue_v1"))

            var position = 1
            var current = next
            if (current is RootLessonStep.Introduction) {
                compose.onNodeWithTag("study-swipe-card").performScrollTo().performTouchInput { swipeRight() }
                compose.onNodeWithTag("personal-root-step-0").assertExists()
                assertEquals(1, prefs.getInt("personal_cursor_v2", -1))
                assertTrue(store.readSession(session).isEmpty())
                compose.onNodeWithTag("study-swipe-card").performScrollTo().performTouchInput { swipeLeft() }
                assertEquals(next, waitForRootStep(prefs, runtime, 1))
            }
            while (current is RootLessonStep.Introduction) {
                val taught = current.targetIds
                compose.onNodeWithTag("study-swipe-card").performScrollTo().performTouchInput { swipeLeft() }
                position++
                current = waitForRootStep(prefs, runtime, position)
                assertTrue(taught.all { prefs.contains("viewed_" + it) })
                assertTrue(store.readSession(session).isEmpty())
            }
            val exercise = current as RootLessonStep.Exercise
            assertTrue(exercise.mode == RootExerciseMode.FORWARD || exercise.mode == RootExerciseMode.CONTEXT_RECOGNITION)
            val question = requireNotNull(runtime.bank.choice(exercise.wordId, exercise.mode, session.hashCode().toLong() + position))
            compose.onNode(hasText(question.options[question.correctIndex].text) and isSelectable())
                .performScrollTo().performClick()
            waitForRootStep(prefs, runtime, position + 1)
            val evidence = store.readSession(session).single()
            assertEquals(exercise.wordId, evidence.wordId)
            assertEquals(Outcome.CORRECT, evidence.outcome)
            assertEquals(Skill.RECOGNITION, evidence.skill)
            assertEquals(if (exercise.mode == RootExerciseMode.CONTEXT_RECOGNITION) Prompt.CONTEXT else Prompt.TEXT_CHOICE, evidence.prompt)
        }
    }

    @Test fun overdueRecognitionStartsBeforeNewWordsAndResumesAfterBack() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        assertTrue(prefs.edit().clear().putBoolean("placement_complete", true)
            .putInt("placement_band", 1).putLong("viewed_he-001", 0L).commit())
        val store = ProgressStore(context)
        val catalog = (com.jancoo.hebrewlearning.data.CatalogRepository({ context.assets.open(it) }, true)
            .load() as com.jancoo.hebrewlearning.data.CatalogState.Ready).catalog
        val runtime = requireNotNull(catalog.rootRuntime)
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForEnabledStart()
            compose.onNodeWithTag("journey-start").performClick()
            val first = waitForRootStep(prefs, runtime, 0)
            assertEquals(RootLessonStep.Exercise("he-001", RootExerciseMode.FORWARD), first)
            val queue = requireNotNull(prefs.getString("personal_queue_v2", null))
            val session = requireNotNull(prefs.getString("personal_session_v2", null))
            val plan = requireNotNull(RootLessonQueueCodec.decode(queue, runtime.curriculum))
            assertTrue(plan.newIds.isNotEmpty())
            val question = requireNotNull(runtime.bank.choice("he-001", RootExerciseMode.FORWARD, session.hashCode().toLong()))
            compose.onNode(hasText(question.options[question.correctIndex].text) and isSelectable())
                .performScrollTo().performClick()
            val next = waitForRootStep(prefs, runtime, 1)
            val evidence = store.readSession(session).single()
            assertEquals("he-001", evidence.wordId)
            assertEquals(Outcome.CORRECT, evidence.outcome)
            compose.onNodeWithText("Назад").performClick()
            waitForEnabledStart()
            compose.onNodeWithTag("journey-start").performClick()
            assertEquals(next, waitForRootStep(prefs, runtime, 1))
            assertEquals(queue, prefs.getString("personal_queue_v2", null))
            assertEquals(session, prefs.getString("personal_session_v2", null))
            assertEquals(listOf(evidence), store.readSession(session))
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
            compose.onNodeWithText("Сложность 2 из 6").assertExists()
            compose.onNodeWithContentDescription("Прогресс до следующей главы").assertExists()
            compose.onNodeWithTag("journey-start").assertExists()
            compose.onNodeWithText("Самостоятельное обучение по категориям").performScrollTo().performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Категории слов").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Категории слов").assertIsDisplayed()
            compose.onNodeWithText("Текущий этап: Слова").assertDoesNotExist()
            compose.onNode(hasText("Прогресс") and isSelectable()).performClick()
            compose.waitUntil(30_000) { compose.onAllNodesWithText("1 из 680 слов").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Мой прогресс").assertExists()
            compose.onNodeWithText("Открыть словарь  ›").performScrollTo().performClick()
            compose.onNodeWithText("Изученные (1)").assertExists()
            compose.onNodeWithText("Все (680)").performClick()
            compose.onNodeWithText("Все (680)").assertIsSelected()
            compose.onNode(hasSetTextAction()).performTextInput("дом")
            compose.onNodeWithText("Все (680)").assertIsSelected()
            compose.onNodeWithText("Назад").performClick()
            compose.onNodeWithText("Мой прогресс").assertExists()
            compose.onNodeWithText("Настройки").performClick()
            compose.onNodeWithText("Светлая").assertDoesNotExist()
            compose.onNodeWithText("Тёмная").assertDoesNotExist()
            compose.onNodeWithText("Системная").assertDoesNotExist()
            compose.runOnIdle { assertEquals(2, prefs.getInt("theme", 0)) }
            compose.onNode(hasText("Обучение") and isSelectable()).performClick()
            compose.waitUntil(30_000) { compose.onAllNodes(hasTestTag("journey-start") and isEnabled()).fetchSemanticsNodes().size == 1 }
            assertEquals(2, store.read().size)
        }
    }
}
