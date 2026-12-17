package com.jancoo.hebrewlearning.adaptive

/** Separate learning exposure, recognition evidence and ASR matches. No mastery claims. */
internal data class ProgressOverview(
    val viewed: Set<String>,
    val tested: Set<String>,
    val confirmed: Set<String>,
    val spokenMatches: Set<String>,
    val answers: Int,
    val historicallyConfirmed: Set<String> = confirmed,
) {
    val learnedWords: Set<String> get() = viewed + historicallyConfirmed

    companion object {
        fun from(ids: Set<String>, viewedIds: Set<String>, history: List<Evidence>): ProgressOverview {
            val events = history.filter { it.wordId in ids }
            val tested = events.filter { it.skill == Skill.RECOGNITION &&
                it.outcome in setOf(Outcome.CORRECT, Outcome.INCORRECT) }.map { it.wordId }.toSet()
            val confirmed = ReviewPolicy.states(events).filter { (key, state) ->
                key.second == Skill.RECOGNITION && state.streak >= 2
            }.keys.map { it.first }.toSet()
            val spoken = events.filter { it.outcome == Outcome.ASR_MATCH }.map { it.wordId }.toSet()
            val attained = PersonalLessonPlanner.milestones(ids, viewedIds, events)
            val historical = attained.filterValues { it == LearningMilestone.CONSOLIDATED }.keys
            return ProgressOverview(viewedIds.intersect(ids), tested, confirmed, spoken, events.size, historical)
        }
    }
}
