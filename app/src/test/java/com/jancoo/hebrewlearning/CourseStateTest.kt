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
}
