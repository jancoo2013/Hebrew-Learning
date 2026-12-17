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
        /** Actual displayed word IDs and correctness, not a regenerated fixed question set. */
        fun fromResults(level: Int, wordNumbers: IntArray, results: IntArray, atMs: Long): PlacementSubmission {
            require(level in 0..6 && atMs >= 0)
            val count = if (level == 0) 0 else 5
            require(wordNumbers.size == count && results.size == count)
            require(wordNumbers.toSet().size == count && wordNumbers.all { it in 1..500 })
            require(results.all { it == 0 || it == 1 })
            val events = wordNumbers.mapIndexed { i, number ->
                Evidence("he-" + number.toString().padStart(3, '0'), Skill.RECOGNITION,
                    Prompt.TEXT_CHOICE, atMs, if (results[i] == 1) Outcome.CORRECT else Outcome.INCORRECT)
            }
            return PlacementSubmission(Placement.result(level, results.sum()), events)
        }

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
