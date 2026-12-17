package com.jancoo.hebrewlearning

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import com.jancoo.hebrewlearning.adaptive.*
import org.junit.Assert.*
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

    @Test fun progressUsesActualHistoryDictionaryFiltersAndThemeSurviveNavigation() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("heb_ui", Context.MODE_PRIVATE)
        prefs.edit().clear().putBoolean("placement_complete", true).putInt("placement_band", 2).putInt("placement_level", 2)
            .putLong("viewed_he-001", 1L).putInt("theme", 1).commit()
        val store = ProgressStore(context)
        store.appendOnce("nav-test-1", Evidence("he-001", Skill.RECOGNITION, Prompt.TEXT_CHOICE, 1, Outcome.CORRECT))
        store.appendOnce("nav-test-2", Evidence("he-001", Skill.RECOGNITION, Prompt.TEXT_CHOICE, 600001, Outcome.CORRECT))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.waitUntil(30_000) { compose.onAllNodesWithText("Подробнее  ›").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Мой путь в иврите").assertExists()
            compose.onNodeWithText("Сложность 2 из 6").assertExists()
            compose.onNodeWithContentDescription("Прогресс до следующей главы").assertExists()
            compose.onNodeWithText("Продолжить обучение").assertExists()
            compose.onNodeWithText("Самостоятельное обучение по категориям").performScrollTo().performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Категории слов").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Категории слов").assertIsDisplayed()
            compose.onNodeWithText("Подробнее  ›").performScrollTo().performClick()
            compose.waitUntil(30_000) { compose.onAllNodesWithText("1 из 524 слов").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Мой прогресс").assertExists()
            compose.onNodeWithText("Открыть словарь  ›").performScrollTo().performClick()
            compose.onNodeWithText("Изученные (1)").assertExists()
            compose.onNodeWithText("Все (524)").performClick()
            compose.onNodeWithText("Все (524)").assertIsSelected()
            compose.onNode(hasSetTextAction()).performTextInput("дом")
            compose.onNodeWithText("Все (524)").assertIsSelected()
            compose.onNodeWithText("Назад").performClick()
            compose.onNodeWithText("Мой прогресс").assertExists()
            compose.onNodeWithText("Настройки").performClick()
            compose.onNodeWithText("Тёмная").performClick()
            compose.runOnIdle { assertEquals(2, prefs.getInt("theme", 0)) }
            compose.onNodeWithText("Обучение").performClick()
            compose.waitUntil(30_000) { compose.onAllNodesWithText("Подробнее  ›").fetchSemanticsNodes().isNotEmpty() }
            assertEquals(2, store.read().size)
        }
    }
}
