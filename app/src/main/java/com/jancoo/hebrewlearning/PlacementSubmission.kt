package com.jancoo.hebrewlearning

import com.jancoo.hebrewlearning.adaptive.Evidence
import com.jancoo.hebrewlearning.adaptive.Outcome
import com.jancoo.hebrewlearning.adaptive.Prompt
import com.jancoo.hebrewlearning.adaptive.Skill

/** A completed placement quiz supplies recognition evidence only.
 * Selecting a level or viewing examples never creates knowledge evidence. */
internal data class PlacementSubmission private constructor(
    val result: PlacementResult,
    val evidence: List<Evidence>,
) {
    companion object {
        fun fromAnswers(level: Int, answers: IntArray, atMs: Long): PlacementSubmission {
            require(level in 0..6 && atMs >= 0)
            if (level == 0) {
                require(answers.isEmpty())
                return PlacementSubmission(Placement.result(0, 0), emptyList())
            }
            val questions = Placement.questions(level)
            require(answers.size == questions.size)
            val events = questions.mapIndexed { i, question ->
                require(answers[i] in question.options.indices)
                Evidence(question.id, Skill.RECOGNITION, Prompt.TEXT_CHOICE, atMs,
                    if (answers[i] == question.correct) Outcome.CORRECT else Outcome.INCORRECT)
            }
            return PlacementSubmission(Placement.result(level, events.count { it.outcome == Outcome.CORRECT }), events)
        }
    }
}
