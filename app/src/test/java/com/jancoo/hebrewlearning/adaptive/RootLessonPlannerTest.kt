package com.jancoo.hebrewlearning.adaptive

import org.junit.Assert.*
import org.junit.Test

class RootLessonPlannerTest {
    private fun id(n: Int) = "he-" + n.toString().padStart(3, '0')
    private val standard = RootCapabilities(forward = true, reverse = true)
    private fun curriculum(
        bands: Map<String, Int>,
        families: List<RootFamily> = emptyList(),
        caps: Map<String, RootCapabilities> = bands.keys.associateWith { standard },
    ) = RootCurriculum(bands, families, caps)
    private fun answer(id: String, time: Long, outcome: Outcome = Outcome.CORRECT,
                       prompt: Prompt = Prompt.TEXT_CHOICE) =
        Evidence(id, Skill.RECOGNITION, prompt, time, outcome)
    private val anchor = id(3)
    private val food = id(182)
    private val dish = id(525)
    private val edible = id(526)
    private val family = RootFamily(anchor, listOf(food, dish, edible))
    private val familyBands = mapOf(anchor to 1, food to 1, dish to 2, edible to 3)

    @Test fun familyChargesEachNewWordAndNeverShowsAnUnselectedAdvancedRelative() {
        val c = curriculum(familyBands, listOf(family))
        val plan = RootLessonPlanner.plan(c, 1, emptyList(), emptyMap(), 0)
        assertEquals(setOf(anchor, food, dish), plan.newIds)
        assertEquals(1, plan.introductions.size)
        assertEquals(listOf(anchor, food, dish), plan.introductions.single().visibleIds)
        assertEquals(3, plan.exercises.count { it.mode == RootExerciseMode.FORWARD })
        assertEquals(3, plan.exercises.count { it.mode == RootExerciseMode.REVERSE })
        assertFalse(edible in plan.targetIds)
        assertEquals(setOf(family.presentationId), plan.missingArtwork(emptySet()))
        assertTrue(plan.missingArtwork(setOf(family.presentationId)).isEmpty())
    }

    @Test fun easierRelativeDoesNotRequireHarderUnknownAnchor() {
        val c = curriculum(mapOf(anchor to 5, food to 1), listOf(RootFamily(anchor, listOf(food))))
        val plan = RootLessonPlanner.plan(c, 1, emptyList(), emptyMap(), 0)
        assertEquals(setOf(food), plan.newIds)
        assertEquals("word-" + food, plan.introductions.single().presentationId)
        assertEquals(listOf(food), plan.introductions.single().visibleIds)
    }

    @Test fun knownAnchorIsContextNotNewTarget() {
        val c = curriculum(familyBands, listOf(family))
        val history = listOf(answer(anchor, 0), answer(anchor, 600_000))
        val plan = RootLessonPlanner.plan(c, 1, history, mapOf(anchor to 0L), 600_001)
        assertEquals(setOf(food, dish), plan.newIds)
        assertEquals(listOf(anchor, food, dish), plan.introductions.single().visibleIds)
        assertFalse(anchor in plan.targetIds)
    }

    @Test fun overlappingFamiliesAndExtensionsDoNotDuplicateTargets() {
        val other = id(70)
        val extension = id(535)
        val c = curriculum(mapOf(anchor to 1, food to 1, other to 1, extension to 1),
            listOf(RootFamily(anchor, listOf(food), listOf(extension)), RootFamily(other, listOf(food))))
        val plan = RootLessonPlanner.plan(c, 1, emptyList(), emptyMap(), 0)
        assertEquals(3, plan.newIds.size)
        assertEquals(3, plan.introductions.sumOf { it.targetIds.size })
        val extensionOnly = RootLessonPlanner.plan(
            curriculum(mapOf(anchor to 5, extension to 1), listOf(RootFamily(anchor, emptyList(), listOf(extension)))),
            1, emptyList(), emptyMap(), 0)
        assertEquals("word-" + extension, extensionOnly.introductions.single().presentationId)
    }

    @Test fun overdueReviewDebtTakesAllTenSlotsAcrossBands() {
        val ids = (101..115).map(::id)
        val c = curriculum(ids.associateWith { if (it == ids.first()) 6 else 1 })
        val history = ids.take(11).mapIndexed { i, word -> answer(word, i.toLong(), Outcome.INCORRECT) }
        val plan = RootLessonPlanner.plan(c, 1, history, emptyMap(), ReviewPolicy.DAY)
        assertEquals(10, plan.targetIds.size)
        assertTrue(plan.introductions.isEmpty())
        assertTrue(ids.first() in plan.targetIds)
        assertFalse(ids[11] in plan.targetIds)
    }

    @Test fun nineReviewsLeaveOnlyOneFreshWordAndNoStretchProbe() {
        val ids = (101..112).map(::id)
        val c = curriculum(ids.associateWith { if (it == ids.last()) 2 else 1 })
        val history = ids.take(9).map { answer(it, 0, Outcome.INCORRECT) }
        val plan = RootLessonPlanner.plan(c, 1, history, emptyMap(), ReviewPolicy.DAY)
        assertEquals(10, plan.targetIds.size)
        assertEquals(1, plan.newIds.size)
        assertFalse(ids.last() in plan.targetIds)
    }

    @Test fun isolatedHomographsAreNeverScheduledEvenIfLegacyBankOffersThem() {
        val homograph = id(6)
        val newSense = id(677)
        val ordinary = id(100)
        val c = curriculum(mapOf(homograph to 1, newSense to 1, ordinary to 1), caps = mapOf(
            homograph to standard.copy(recall = true),
            newSense to standard.copy(contextualRecognition = true, recall = true),
            ordinary to standard))
        val plan = RootLessonPlanner.plan(c, 1, emptyList(), emptyMap(), 0)
        assertFalse(homograph in plan.targetIds)
        assertEquals(listOf(RootExerciseMode.CONTEXT_RECOGNITION),
            plan.exercises.filter { it.wordId == newSense }.map { it.mode })
    }

    @Test fun oldAmbiguousAnswersAreNotNewContextualMastery() {
        val word = id(677)
        val c = curriculum(mapOf(word to 1), caps = mapOf(word to RootCapabilities(contextualRecognition = true)))
        val plan = RootLessonPlanner.plan(c, 1, listOf(answer(word, 0), answer(word, 600_000)), emptyMap(), 600_001)
        assertEquals(setOf(word), plan.newIds)
        assertEquals(RootExerciseMode.CONTEXT_RECOGNITION, plan.exercises.single().mode)
    }

    @Test fun recallCanBeDueWhileRecognitionIsNot() {
        val word = id(100)
        val c = curriculum(mapOf(word to 4), caps = mapOf(word to standard.copy(recall = true)))
        val history = listOf(answer(word, 0), answer(word, 600_000))
        val plan = RootLessonPlanner.plan(c, 1, history, emptyMap(), 600_001)
        assertEquals(listOf(RootLessonStep.Exercise(word, RootExerciseMode.RECALL)), plan.steps)
        assertFalse(plan.earlyPractice)
    }

    @Test fun technicalRetryAndSkippedDoNotConsumeFreshWordBudgetOrConfirmKnowledge() {
        val ids = (101..125).map(::id)
        val c = curriculum(ids.associateWith { 1 })
        val history = ids.take(20).map { answer(it, 0) }
        val noise = listOf(answer(ids[0], 1, Outcome.TECHNICAL_RETRY), answer(ids[1], 1, Outcome.SKIPPED))
        val clean = RootLessonPlanner.plan(c, 1, history, emptyMap(), 2)
        val noisy = RootLessonPlanner.plan(c, 1, history + noise, emptyMap(), 2)
        assertEquals(5, clean.newIds.size)
        assertEquals(clean.newIds, noisy.newIds)
    }

    @Test fun earlyPracticeIsMarkedAndCannotAdvanceExistingSpacing() {
        val word = id(101)
        val c = curriculum(mapOf(word to 1))
        val prior = answer(word, 0)
        val plan = RootLessonPlanner.plan(c, 1, listOf(prior), emptyMap(), 1)
        assertTrue(plan.earlyPractice)
        assertEquals(listOf(RootLessonStep.Exercise(word, RootExerciseMode.FORWARD)), plan.steps)
        assertEquals(ReviewPolicy.states(listOf(prior)), ReviewPolicy.states(listOf(prior, answer(word, 1))))
    }

    @Test fun codecRoundTripsAndRejectsLegacyCorruptAndUnsafeQueues() {
        val c = curriculum(familyBands, listOf(family))
        val plan = RootLessonPlanner.plan(c, 1, emptyList(), emptyMap(), 0)
        val encoded = RootLessonQueueCodec.encode(plan)
        assertEquals(plan, RootLessonQueueCodec.decode(encoded, c))
        assertNull(RootLessonQueueCodec.decode("he-003:INTRO,he-003:FORWARD", c))
        assertNull(RootLessonQueueCodec.decode(encoded + "\nE|he-003|FORWARD", c))
        assertNull(RootLessonQueueCodec.decode(encoded.replace("root-card-he-003", "root-card-he-182"), c))
        assertNull(RootLessonQueueCodec.decode("root-lesson-v2|0\nE|he-006|FORWARD", c))
        assertNull(RootLessonQueueCodec.decode("root-lesson-v2|0\nI|word-he-003|he-003|he-003", c))
        assertNull(RootLessonQueueCodec.decode(encoded, curriculum(familyBands)))
    }

    @Test fun everyBandAllowsIndependentTargetsWithValidatedQuestions() {
        for (band in 1..6) {
            val word = id(100 + band)
            val c = curriculum(mapOf(word to band))
            val plan = RootLessonPlanner.plan(c, band, emptyList(), emptyMap(), 0)
            assertEquals(setOf(word), plan.newIds)
            assertTrue(plan.validFor(c))
        }
    }

    @Test fun repeatedAsrMatchesDoNotConsumeAllNewWordSlots() {
        val ids = (101..115).map(::id)
        val c = curriculum(ids.associateWith { 1 }, caps = ids.associateWith {
            RootCapabilities(forward = true, recall = true)
        })
        val t = ReviewPolicy.DAY
        val history = ids.take(10).flatMap {
            listOf(answer(it, 0), answer(it, 600_000),
                Evidence(it, Skill.RECALL, Prompt.RUSSIAN_TO_HEBREW, 1, Outcome.ASR_MATCH),
                Evidence(it, Skill.RECALL, Prompt.RUSSIAN_TO_HEBREW, t + 2, Outcome.ASR_MATCH),
                answer(it, t + 2))
        }
        val plan = RootLessonPlanner.plan(c, 1, history, emptyMap(), t + 3)
        assertTrue(plan.newIds.isNotEmpty())
        assertEquals(0, ReviewPolicy.states(history).getValue(ids.first() to Skill.RECALL).streak)
    }

    @Test fun technicalRetryDefersRecallWithoutPenalizingKnowledge() {
        val ids = (101..115).map(::id)
        val c = curriculum(ids.associateWith { 1 }, caps = ids.associateWith {
            RootCapabilities(forward = true, recall = true)
        })
        val history = ids.take(10).flatMap {
            listOf(answer(it, 0), answer(it, 600_000),
                Evidence(it, Skill.RECALL, Prompt.RUSSIAN_TO_HEBREW, 600_001, Outcome.TECHNICAL_RETRY))
        }
        val plan = RootLessonPlanner.plan(c, 1, history, emptyMap(), 600_002)
        assertTrue(plan.newIds.isNotEmpty())
        assertTrue(ids.take(10).all { it to Skill.RECALL !in ReviewPolicy.states(history) })
    }
}
