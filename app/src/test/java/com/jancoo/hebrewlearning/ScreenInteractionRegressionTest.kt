package com.jancoo.hebrewlearning

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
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

    @Test fun actionButtonGlowsGreenOnlyWhilePressedAndRetainsDimensions() {
        var clicks = 0
        var enabled by mutableStateOf(true)
        val pressed = SemanticsMatcher.expectValue(ActionPressedKey, true)
        val idle = SemanticsMatcher.expectValue(ActionPressedKey, false)
        compose.setContent {
            MaterialTheme(colorScheme = appColorScheme(true), typography = appTypography()) {
                ReferenceButton(onClick = { clicks++ }, enabled = enabled,
                    modifier = Modifier.testTag("press-test")) { androidx.compose.material3.Text("Озвучить") }
            }
        }
        val button = compose.onNodeWithTag("press-test")
        button.assert(idle)
        val bounds = button.fetchSemanticsNode().boundsInRoot
        button.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(200)
        button.assert(pressed)
        assertEquals(bounds, button.fetchSemanticsNode().boundsInRoot)
        button.performTouchInput { cancel() }
        button.assert(idle)
        compose.runOnIdle { assertEquals(0, clicks) }
        button.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(200)
        button.assert(pressed)
        button.performTouchInput { up() }
        button.assert(idle)
        compose.runOnIdle { assertEquals(1, clicks); enabled = false }
        button.performTouchInput { down(center); advanceEventTime(150); up() }
        button.assert(idle).assertIsNotEnabled()
        compose.runOnIdle { assertEquals(1, clicks) }
    }

    @Test fun spokenFeedbackAlwaysShowsTargetAndOffersCompactListeningOnlyOnFailure() {
        val entry = VocabularyEntry("he-001", "home_objects", "בית", "ба́йит", "дом", "בַּיִת")
        var outcome by mutableStateOf(com.jancoo.hebrewlearning.adaptive.Outcome.INCORRECT)
        var dark by mutableStateOf(false)
        var taps = 0
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                val speaker = rememberOfflineHebrewSpeaker()
                Column(Modifier.fillMaxSize().testTag("recall-test-container")) {
                    RecallAnswerFeedback(entry, outcome, speaker) { taps++ }
                }
            }
        }
        for (theme in listOf(false, true)) {
            compose.runOnIdle { dark = theme; outcome = com.jancoo.hebrewlearning.adaptive.Outcome.INCORRECT }
            val correctWord = compose.onNodeWithTag("recall-correct-word")
            correctWord.assertTextEquals("בַּיִת")
            correctWord.assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "Ответ не подтверждён"))
            compose.onNodeWithText("בת").assertDoesNotExist()
            val listen = compose.onNodeWithTag("recall-listen")
            listen.assertExists()
            assertTrue(listen.fetchSemanticsNode().boundsInRoot.width <
                compose.onNodeWithTag("recall-test-container").fetchSemanticsNode().boundsInRoot.width / 2)
            compose.runOnIdle { outcome = com.jancoo.hebrewlearning.adaptive.Outcome.TECHNICAL_RETRY }
            correctWord.assertTextEquals("בַּיִת")
            listen.assertExists()
            compose.runOnIdle { outcome = com.jancoo.hebrewlearning.adaptive.Outcome.ASR_MATCH }
            correctWord.assertTextEquals("בַּיִת")
            correctWord.assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "Ответ совпал"))
            listen.assertDoesNotExist()
        }
        compose.runOnIdle { outcome = com.jancoo.hebrewlearning.adaptive.Outcome.INCORRECT }
        compose.onNodeWithTag("recall-listen").performClick()
        compose.onNodeWithTag("recall-correct-word").assert(SemanticsMatcher.expectValue(
            androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "Ответ не подтверждён"))
        compose.runOnIdle { assertEquals(1, taps) }
    }

    @Test fun recallHintPlaysCorrectHebrewAndCountsAsRevealedWhileSkipIsSeparate() {
        val entry = VocabularyEntry("he-001", "home_objects", "בית", "ба́йит", "дом", "בַּיִת")
        var question by mutableIntStateOf(0)
        val played = mutableListOf<String>()
        val results = mutableListOf<com.jancoo.hebrewlearning.adaptive.Outcome>()
        compose.setContent {
            MaterialTheme(colorScheme = appColorScheme(true), typography = appTypography()) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val speech = remember { com.jancoo.hebrewlearning.asr.SpeechAttempt(context) }
                Column(Modifier.fillMaxSize()) {
                    key(question) {
                        RecallQuestion(entry, speech, { true }, hintPlayback = { played.add(it) }) {
                            results.add(it)
                        }
                    }
                }
            }
        }
        val listen = compose.onNodeWithTag("recall-hint")
        val skip = compose.onNodeWithTag("recall-skip")
        compose.onNodeWithText("Показать ответ").assertDoesNotExist()
        listen.assertTextEquals("Прослушать ответ").assert(SemanticsMatcher.expectValue(ActionPaperKey, false))
        skip.assertTextEquals("Пропустить").assert(SemanticsMatcher.expectValue(ActionPaperKey, true))
        val l = listen.fetchSemanticsNode().boundsInRoot
        val s = skip.fetchSemanticsNode().boundsInRoot
        assertEquals(l.center.x, s.center.x, 1f)
        assertEquals(l.width, s.width, 1f)
        assertTrue(s.top > l.bottom)
        listen.performClick()
        compose.onNodeWithTag("recall-correct-word").assertTextEquals("בַּיִת")
        compose.onNodeWithTag("recall-hint").assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf("בַּיִת"), played); assertTrue(results.isEmpty()) }
        compose.onNodeWithText("Следующее задание").performClick()
        compose.runOnIdle {
            assertEquals(listOf(com.jancoo.hebrewlearning.adaptive.Outcome.REVEALED), results)
            question++
        }
        compose.onNodeWithTag("recall-skip").performClick()
        compose.runOnIdle {
            assertEquals(listOf("בַּיִת"), played)
            assertEquals(listOf(com.jancoo.hebrewlearning.adaptive.Outcome.REVEALED,
                com.jancoo.hebrewlearning.adaptive.Outcome.SKIPPED), results)
        }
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
        compose.onNodeWithContentDescription("Сложность 2 из 3").assertExists()
        up.performClick()
        up.assertIsNotEnabled()
        compose.onNodeWithContentDescription("Сложность 3 из 3").assertExists()
        compose.onNodeWithContentDescription("Сложность 3 из 3").performTouchInput { swipeDown() }
        compose.onNodeWithContentDescription("Сложность 2 из 3").assertExists()
        down.performClick()
        compose.onNodeWithContentDescription("Сложность 1 из 3").assertExists()
        down.assertIsNotEnabled()
        compose.runOnIdle { dark = true; enabled = false }
        up.assertIsNotEnabled()
        down.assertIsNotEnabled()
        compose.runOnIdle { assertEquals(listOf(5,4,2), changes) }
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
        compose.onNodeWithText(reference.russian).assertDoesNotExist()
        compose.onNodeWithText(reference.niqqud).assertDoesNotExist()
        compose.onNodeWithText(entry.hebrew).assertExists()
        compose.onNodeWithText(entry.pronunciation).assertExists()
        compose.onNodeWithText(reference.english).assertDoesNotExist()
        compose.onNodeWithText(reference.englishExample).assertDoesNotExist()
        compose.runOnIdle { dark = true }
        compose.onNodeWithText(entry.translation).assertExists()
        compose.onNodeWithText(reference.englishExample).assertDoesNotExist()
    }

    @Test fun journeyShowsChapterProgressAndOnlyWordsIsInteractive() {
        var chapter by mutableStateOf(com.jancoo.hebrewlearning.adaptive.ChapterProgress(2, 65))
        var dark by mutableStateOf(true)
        var clicks = 0
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                Column {
                    JourneyChapterScale(chapter)
                    JourneyScene(onWords = { clicks++ })
                }
            }
        }
        compose.onNodeWithContentDescription("Прогресс до следующей главы").assertExists()
        compose.onNodeWithText("65%").assertExists()
        listOf("א", "ב", "ג", "ד").forEach { compose.onNodeWithText(it).assertDoesNotExist() }
        compose.onNodeWithText("Живой диалог").assertHasNoClickAction()
        compose.onNodeWithText("Фразы").assertHasNoClickAction()
        compose.onNodeWithText("Слова").assertHasNoClickAction()
        compose.onAllNodes(hasTestTag("journey-start") and hasText("Начать обучение")).assertCountEquals(1)
        compose.onNodeWithTag("journey-start").assertIsEnabled().assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, clicks); chapter = com.jancoo.hebrewlearning.adaptive.ChapterProgress(2, 64); dark = false }
        compose.onNodeWithText("64%").assertExists()
        compose.onNodeWithText("Фразы").assertHasNoClickAction()
        compose.onNodeWithText("Слова").assertHasNoClickAction()
        compose.onAllNodes(hasTestTag("journey-start") and hasText("Начать обучение")).assertCountEquals(1)
        compose.onNodeWithTag("journey-start").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(2, clicks) }
    }

    @Test fun routeStartIsInsideTheRouteBelowStagesAndDisabledUntilReadyInBothThemes() {
        var dark by mutableStateOf(true)
        var enabled by mutableStateOf(false)
        var clicks = 0
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                androidx.compose.foundation.layout.Box(
                    androidx.compose.ui.Modifier.fillMaxSize()
                ) {
                    JourneyScene(onWords = { clicks++ }, startEnabled = enabled)
                }
            }
        }
        for (theme in listOf(true, false)) {
            compose.runOnIdle { dark = theme; enabled = false }
            val start = compose.onNodeWithTag("journey-start")
            start.assertIsNotEnabled()
            compose.runOnIdle { enabled = true }
            start.assertIsEnabled()
            val route = compose.onNodeWithTag("learning-route").fetchSemanticsNode().boundsInRoot
            val button = start.fetchSemanticsNode().boundsInRoot
            val words = compose.onNodeWithText("Слова").fetchSemanticsNode().boundsInRoot
            assertTrue("Button must remain in route bounds", button.left >= route.left - 1 &&
                button.right <= route.right + 1 && button.top >= route.top && button.bottom <= route.bottom + 1)
            assertTrue("Button must sit below the stage cards", button.center.y > words.center.y)
            assertTrue("Button must be compact", button.width <= route.width * .74f)
            compose.onAllNodes(hasTestTag("journey-start") and hasText("Начать обучение")).assertCountEquals(1)
            compose.onNodeWithText("Фразы").assertHasNoClickAction()
            compose.onNodeWithText("Живой диалог").assertHasNoClickAction()
            start.performClick()
        }
        compose.runOnIdle { assertEquals(2, clicks) }
    }

    @Test fun progressRouteOpensDictionaryNotLessonInBothThemes() {
        var dark by mutableStateOf(true)
        var clicks = 0
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                ReferenceProgressRoute { clicks++ }
            }
        }
        for (theme in listOf(true, false)) {
            compose.runOnIdle { dark = theme }
            compose.onNodeWithTag("journey-start").assertDoesNotExist()
            compose.onNodeWithText("Начать обучение").assertDoesNotExist()
            val words = compose.onNodeWithContentDescription("Открыть изученные слова")
            val phrases = compose.onNodeWithText("Фразы")
            val dialogue = compose.onNodeWithText("Живой диалог")
            assertTrue(words.fetchSemanticsNode().boundsInRoot.center.y < phrases.fetchSemanticsNode().boundsInRoot.center.y)
            assertTrue(phrases.fetchSemanticsNode().boundsInRoot.center.y < dialogue.fetchSemanticsNode().boundsInRoot.center.y)
            words.assertHasClickAction().performClick()
        }
        compose.runOnIdle { assertEquals(2, clicks) }
    }

    @Test fun placementProbesHarderWordsBeforeAdvancingAndCommitsActualAnswers() {
        var result: Triple<Int, IntArray, IntArray>? = null
        val feedbackGates = List(10) { CompletableDeferred<Unit>() }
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
        compose.onNodeWithText("Два года и более").performScrollTo().performClick()
        compose.onNodeWithText("Начать проверку").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Начальная проверка").assertExists()
        val bank = RecognitionBank.questions(catalog.entries)
        val chosen = mutableListOf<String>()
        for (i in 0..9) {
            val position = i + 1
            compose.onNodeWithText("Вопрос " + position + " из 10").assertIsDisplayed()
            compose.onAllNodes(isSelectable()).assertCountEquals(4)
            val visibleTexts = compose.onAllNodes(hasText("", substring = true), useUnmergedTree = true)
                .fetchSemanticsNodes().flatMap { node ->
                    node.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text).orEmpty().map { it.text }
                }.toSet()
            val words = catalog.entries.filter { it.hebrew in visibleTexts &&
                bank.getValue(it.id).options.all { option -> option in visibleTexts } }
            assertEquals("Expected one matching visible prompt", 1, words.size)
            val word = words.single()
            assertEquals(if (i < 5) listOf(5,5,5,6,6)[i] else 6, catalog.difficultyBands.getValue(word.id))
            assertFalse(word.id in chosen)
            chosen.add(word.id)
            val question = bank.getValue(word.id)
            val expectedCorrect = i < 5
            val answer = if (i == 9) "Не знаю" else question.options[if (expectedCorrect) question.correct else (question.correct + 1) % 3]
            val option = compose.onNode(hasText(answer) and isSelectable())
            option.performScrollTo().performClick()
            compose.waitForIdle()
            compose.onNodeWithText("✓").assertExists()
            if (expectedCorrect) {
                compose.onNodeWithText("Правильно").assertExists()
                compose.onNodeWithText("×").assertDoesNotExist()
            } else {
                compose.onNodeWithText("×").assertExists()
                compose.onNodeWithText("Правильный ответ: " + question.options[question.correct], substring = true).assertExists()
            }
            option.assertIsSelected().assertIsNotEnabled()
            compose.runOnIdle {
                assertEquals(List(i + 1) { if (it < 5) 2000L else 3000L }, requestedDelays)
                assertNull(result)
                assertTrue(feedbackGates[i].complete(Unit))
            }
            compose.waitForIdle()
            if (i < 9) {
                val next = i + 2
                compose.waitUntil(5_000) {
                    compose.onAllNodesWithText("Вопрос " + next + " из 10").fetchSemanticsNodes().size == 1
                }
            }
        }
        compose.runOnIdle {
            val submitted = requireNotNull(result)
            assertEquals(4, submitted.first)
            assertEquals(chosen, submitted.second.map(AdaptivePlacement::wordId))
            assertArrayEquals(IntArray(10) { if (it < 5) 1 else if (it == 9) PlacementCalibration.UNKNOWN else 0 }, submitted.third)
            val evaluated = AdaptivePlacementSubmission.calibrated(submitted.first, submitted.second,
                submitted.third, catalog.difficultyBands, bank.keys, 100)
            assertEquals(4, evaluated.result.suggestedBand)
            assertNull(evaluated.result.confirmedBand)
            assertEquals(1, evaluated.result.unknown)
            assertEquals(10, evaluated.result.answered)
        }
    }
}
