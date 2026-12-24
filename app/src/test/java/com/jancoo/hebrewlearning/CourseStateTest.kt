package com.jancoo.hebrewlearning

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CourseStateTest {
    private val ids = (1..20).map { "he-%03d".format(it) }
    private val session = "11111111-2222-3333-4444-555555555555"

    @Test fun threeOptionalLessonsAccumulateExactlyFifteenQuestions() {
        var state = CourseState()
        repeat(3) { number ->
            state = state.startLesson(PERSONAL_COURSE, ids)
            val lesson = state.lessons.getValue(PERSONAL_COURSE)
            assertEquals(ids.subList(number * 5, number * 5 + 5), lesson.ids)
            assertEquals(0, lesson.cursor)
            repeat(4) { state = state.move(PERSONAL_COURSE, 1) }
            assertEquals(number * 5, state.pending.size)
            assertNull(state.quiz)
            // Looking back must never complete or add the same lesson.
            state = state.move(PERSONAL_COURSE, -1).move(PERSONAL_COURSE, 1)
            assertEquals(number * 5, state.pending.size)
            state = state.move(PERSONAL_COURSE, 1)
            assertEquals((number + 1) * 5, state.pending.size)
            assertNull(state.quiz)
            state = CourseCodec.decode(CourseCodec.encode(state))
        }
        assertEquals((0..2).map { ids.subList(it * 5, it * 5 + 5) }, state.archivedLessons().map { it.ids })
        val quiz = state.beginQuiz(ids.toSet(), session)
        assertEquals(ids.take(15), quiz.quiz!!.ids)
        assertEquals(15, quiz.pending.size)
        var checked = quiz
        repeat(14) { checked = checked.answer(true) }
        assertEquals(15, checked.pending.size)
        checked = checked.answer(false)
        assertTrue(checked.pending.isEmpty())
        assertEquals(ids.take(15), checked.learned)
        assertEquals(14, checked.quiz!!.correct)
    }

    @Test fun categoryAndPersonalLessonsShareHistoryButDoNotDuplicateActiveWords() {
        var state = CourseState().startLesson("home_objects", ids)
        state = state.move("home_objects", 1).startLesson(PERSONAL_COURSE, ids)
        assertEquals(ids.subList(5, 10), state.lessons.getValue(PERSONAL_COURSE).ids)
        assertTrue(state.pending.isEmpty())
        repeat(5) { state = state.move(PERSONAL_COURSE, 1) }
        assertEquals(ids.subList(5, 10), state.pending)
        assertEquals(1, state.lessons.getValue("home_objects").cursor)
        state = CourseCodec.decode(CourseCodec.encode(state))
        repeat(4) { state = state.move("home_objects", 1) }
        assertEquals(ids.subList(5, 10) + ids.take(5), state.pending)
    }

    @Test fun visibleLevelsPreserveFineBandsAndEnterAdjacentGroup() {
        for (band in 1..6) {
            val group = courseLevelForBand(band)
            assertEquals(band, courseBandForLevelChange(band, group))
            for (target in 1..3) assertEquals(target, courseLevelForBand(courseBandForLevelChange(band, target)))
        }
        assertEquals(3, courseBandForLevelChange(2, 2))
        assertEquals(5, courseBandForLevelChange(4, 3))
        assertEquals(4, courseBandForLevelChange(5, 2))
        assertEquals(2, courseBandForLevelChange(3, 1))
    }

    @Test fun levelMapKeepsCompletedLessonNumbersWhenSimplerWordsArriveLater() {
        assertEquals(listOf(1,1,2,2,3,3), (1..6).map(::courseLevelForBand))
        val level1 = courseLevelScope(1)
        val level2 = courseLevelScope(2)
        var state = CourseState().startLesson(level2, ids.subList(5, 10))
        repeat(5) { state = state.move(level2, 1) }
        val old = completedMapLessons(state, ids.associateWith { 1 })
        assertEquals(listOf("Урок 01"), old.map { it.group.title })
        assertEquals(2, old.single().level)
        state = state.startLesson(level1, ids.take(5))
        repeat(5) { state = state.move(level1, 1) }
        val later = completedMapLessons(CourseCodec.decode(CourseCodec.encode(state)), ids.associateWith { 1 })
        assertEquals(old.single(), later.first())
        assertEquals("Урок 02", later.last().group.title)
        assertEquals(1, later.last().level)
        assertEquals(ids.subList(5, 10) + ids.take(5), state.pending)
    }

    @Test fun oldSaveKeepsExactLastLessonAndAllEarlierLearnedWordsWithoutInventingGroups() {
        val old = CourseState(learned = ids.take(10), lessons = mapOf(PERSONAL_COURSE to CourseLesson(ids.subList(5, 10), 5)))
        val oldEncoded = org.json.JSONObject(CourseCodec.encode(old)).apply { remove("completedLessons") }.toString()
        val restored = CourseCodec.decode(oldEncoded)
        assertEquals(old, restored)
        assertEquals(listOf(ids.subList(5, 10), ids.take(5)), restored.reviewGroups(PERSONAL_COURSE) { null }.map { it.ids })
        val next = restored.startLesson(PERSONAL_COURSE, ids)
        assertEquals(ids.subList(5, 10), next.completedLessons.single().ids)
        assertEquals(ids.subList(10, 15), next.lessons.getValue(PERSONAL_COURSE).ids)
        assertEquals(restored.learned, next.learned)
        assertEquals(restored.pending, next.pending)
    }
}
