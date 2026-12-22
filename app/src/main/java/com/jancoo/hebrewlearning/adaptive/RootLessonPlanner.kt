package com.jancoo.hebrewlearning.adaptive

private val rootWordId = Regex("he-[0-9]{3}")
private val knownContextOnly = setOf("he-006", "he-050", "he-369", "he-677", "he-678", "he-680")

internal enum class RootExerciseMode { FORWARD, CONTEXT_RECOGNITION, REVERSE, RECALL }

/** Capabilities come from reviewed question data, never from spelling similarity. */
internal data class RootCapabilities(
    val forward: Boolean = false,
    val contextualRecognition: Boolean = false,
    val reverse: Boolean = false,
    val recall: Boolean = false,
)

internal data class RootFamily(
    val anchorId: String,
    val primaryIds: List<String>,
    val extensionIds: List<String> = emptyList(),
) {
    val presentationId get() = "root-card-" + anchorId
    val primaryWords get() = listOf(anchorId) + primaryIds
    init {
        require(rootWordId.matches(anchorId))
        require(primaryIds.size <= 3)
        val all = primaryWords + extensionIds
        require(all.all(rootWordId::matches) && all.distinct().size == all.size)
    }
}

/** Catalog membership and safe assessment availability are separate. */
internal class RootCurriculum(
    val bands: Map<String, Int>,
    families: List<RootFamily>,
    private val capabilities: Map<String, RootCapabilities>,
    contextOnlyIds: Set<String> = emptySet(),
) {
    val families = families.sortedBy { it.presentationId }
    val contextOnly = (contextOnlyIds + knownContextOnly).intersect(bands.keys)
    private val byPresentation = this.families.associateBy { it.presentationId }
    init {
        require(bands.isNotEmpty() && bands.keys.all(rootWordId::matches))
        require(bands.values.all { it in 1..6 })
        require(capabilities.keys.all { it in bands } && contextOnlyIds.all { it in bands })
        require(byPresentation.size == families.size)
        require(families.all { family -> (family.primaryWords + family.extensionIds).all { it in bands } })
    }

    fun primaryMode(id: String): RootExerciseMode? {
        val capability = capabilities[id] ?: return null
        return when {
            id in contextOnly -> if (capability.contextualRecognition) RootExerciseMode.CONTEXT_RECOGNITION else null
            capability.forward -> RootExerciseMode.FORWARD
            capability.contextualRecognition -> RootExerciseMode.CONTEXT_RECOGNITION
            else -> null
        }
    }

    val eligibleIds: Set<String> get() = bands.keys.filter { primaryMode(it) != null }.toSet()
    fun supports(id: String, mode: RootExerciseMode): Boolean {
        if (primaryMode(id) == null) return false
        val capability = capabilities.getValue(id)
        return when (mode) {
            RootExerciseMode.FORWARD -> id !in contextOnly && capability.forward
            RootExerciseMode.CONTEXT_RECOGNITION -> capability.contextualRecognition
            RootExerciseMode.REVERSE -> id !in contextOnly && capability.reverse
            RootExerciseMode.RECALL -> id !in contextOnly && capability.recall
        }
    }
    fun family(presentationId: String): RootFamily? = byPresentation[presentationId]
}

/** A grouped introduction explicitly declares what is taught and what is already-known context. */
internal sealed interface RootLessonStep {
    data class Introduction(
        val presentationId: String,
        val targetIds: List<String>,
        val visibleIds: List<String>,
    ) : RootLessonStep {
        val illustrationKey get() = presentationId
        init {
            require(targetIds.isNotEmpty() && targetIds.distinct().size == targetIds.size)
            require(visibleIds.size in 1..4 && visibleIds.distinct().size == visibleIds.size)
            require(visibleIds.all(rootWordId::matches) && visibleIds.containsAll(targetIds))
            val first = visibleIds.first()
            require(
                presentationId == "root-card-" + first ||
                    (presentationId == "word-" + first && targetIds == visibleIds && visibleIds.size == 1)
            )
        }
    }
    data class Exercise(val wordId: String, val mode: RootExerciseMode) : RootLessonStep {
        init { require(rootWordId.matches(wordId)) }
    }
}

internal data class RootLessonPlan(val steps: List<RootLessonStep>, val earlyPractice: Boolean = false) {
    val introductions get() = steps.filterIsInstance<RootLessonStep.Introduction>()
    val exercises get() = steps.filterIsInstance<RootLessonStep.Exercise>()
    val newIds get() = introductions.flatMap { it.targetIds }.toSet()
    val targetIds get() = exercises.map { it.wordId }.toSet()

    init {
        val introTargets = introductions.flatMap { it.targetIds }
        require(introTargets.distinct().size == introTargets.size && introTargets.size <= 5)
        require(targetIds.size <= 10 && exercises.distinct().size == exercises.size)
        require(targetIds.containsAll(newIds))
        require(!earlyPractice || introductions.isEmpty())
        for (intro in introductions) {
            require((intro.visibleIds - intro.targetIds.toSet()).none { it in newIds })
            for (id in intro.targetIds) {
                val matching = exercises.filter { it.wordId == id }
                require(matching.any { it.mode in setOf(RootExerciseMode.FORWARD, RootExerciseMode.CONTEXT_RECOGNITION) })
                require(matching.all { steps.indexOf(it) > steps.indexOf(intro) })
            }
        }
    }

    /** Missing artwork is explicit; a plan is not a claim of release readiness. */
    fun missingArtwork(approvedPresentationIds: Set<String>): Set<String> =
        introductions.map { it.illustrationKey }.toSet() - approvedPresentationIds

    fun validFor(curriculum: RootCurriculum): Boolean =
        exercises.all { curriculum.supports(it.wordId, it.mode) } &&
            introductions.all { intro ->
                intro.visibleIds.all { it in curriculum.bands } &&
                    if (intro.presentationId.startsWith("root-card-")) {
                        val family = curriculum.family(intro.presentationId)
                        family != null && intro.visibleIds.first() == family.anchorId &&
                            family.primaryWords.containsAll(intro.visibleIds)
                    } else true
            }
}

/** Pure, deterministic policy. No Android, storage, network, or speech engine dependency. */
internal object RootLessonPlanner {
    private val assessmentOutcomes = setOf(Outcome.CORRECT, Outcome.INCORRECT, Outcome.HINTED, Outcome.REVEALED)
    private val exposureOutcomes = assessmentOutcomes + setOf(Outcome.ASR_MATCH, Outcome.SELF_REPORT)
    private data class Review(val id: String, val recognitionDue: Long, val recallDue: Long, val weak: Int,
                              val recallCooldown: Long) {
        val due get() = minOf(recognitionDue, recallDue)
    }

    // Scheduling cooldown is not mastery evidence. In particular, a successful
    // ASR match or microphone failure cannot keep an overdue recall slot forever.
    private fun retryNotBefore(event: Evidence?): Long {
        val delay = when (event?.outcome) {
            Outcome.ASR_MATCH -> ReviewPolicy.DAY
            Outcome.SKIPPED -> ReviewPolicy.HOUR
            Outcome.TECHNICAL_RETRY -> 10 * 60_000L
            else -> return 0L
        }
        return event.atMs + delay.coerceAtMost(Long.MAX_VALUE - event.atMs)
    }

    fun plan(
        curriculum: RootCurriculum,
        band: Int,
        history: List<Evidence>,
        viewedAt: Map<String, Long>,
        now: Long,
        storyFocus: Set<String> = emptySet(),
        availableCards: Set<String> = curriculum.eligibleIds,
    ): RootLessonPlan {
        require(band in 1..6 && now >= 0 && viewedAt.values.all { it >= 0 })
        val eligible = curriculum.eligibleIds
        if (eligible.isEmpty()) return RootLessonPlan(emptyList())
        // Preserve the stored history. Old ambiguous isolated answers are not evidence
        // of contextual recognition in the new planner.
        val safeHistory = history.filter { event ->
            event.wordId in curriculum.bands &&
                (event.wordId !in curriculum.contextOnly ||
                    (event.skill == Skill.RECOGNITION && event.prompt == Prompt.CONTEXT))
        }
        val states = ReviewPolicy.states(safeHistory)
        val latest = safeHistory.sortedBy { it.atMs }.associateBy { it.wordId to it.skill }
        val exposedAt = viewedAt.filterKeys { it in curriculum.bands }.toMutableMap()
        safeHistory.filter { it.outcome in exposureOutcomes }.forEach { e ->
            exposedAt[e.wordId] = minOf(exposedAt[e.wordId] ?: e.atMs, e.atMs)
        }
        val assessed = safeHistory.filter {
            it.skill == Skill.RECOGNITION && it.outcome in setOf(Outcome.CORRECT, Outcome.INCORRECT)
        }.map { it.wordId }.toSet()
        val budget = PersonalLessonPlanner.newBudget(safeHistory.filter { it.wordId in eligible })
        val known = eligible.filter { it in exposedAt }
        val fresh = (eligible - known.toSet()).intersect(availableCards)
        val review = known.map { id ->
            val exposure = exposedAt.getValue(id)
            val recognition = states[id to Skill.RECOGNITION]
            val recall = states[id to Skill.RECALL]
            // A never-assessed exposure gets its own review slot. Age is preserved,
            // so repeatedly failing one new word cannot permanently starve older debt.
            val recognitionDue = maxOf(if (id !in assessed) minOf(exposure, recognition?.dueMs ?: exposure)
                else recognition?.dueMs ?: exposure, retryNotBefore(latest[id to Skill.RECOGNITION]))
            val recallCooldown = retryNotBefore(latest[id to Skill.RECALL])
            val recallDue = if (curriculum.supports(id, RootExerciseMode.RECALL))
                maxOf(recall?.dueMs ?: exposure, recallCooldown) else Long.MAX_VALUE
            Review(id, recognitionDue, recallDue, minOf(recognition?.streak ?: 0,
                if (recallDue == Long.MAX_VALUE) Int.MAX_VALUE else recall?.streak ?: 0), recallCooldown)
        }.sortedWith(compareBy<Review> { it.due }.thenBy { it.weak }.thenBy { it.id })
        val due = review.filter { it.due <= now }
        // Oldest deadline wins admission; focus may reorder only admitted reviews.
        val selectedReview = promoteWithin(due.take(10), storyFocus, 2) { it.id }
        val allowance = minOf(budget, 10 - selectedReview.size)
        val selectedNew = selectNew(curriculum, fresh, exposedAt.keys, band, allowance, storyFocus)
        val early = selectedReview.isEmpty() && selectedNew.isEmpty() && review.isNotEmpty()
        val old = if (early) review.take(5) else selectedReview
        val introductions = pack(curriculum, selectedNew, exposedAt.keys.intersect(availableCards), band)
        val reviewModes = old.associate { item ->
            val modes = mutableListOf<RootExerciseMode>()
            val recognitionDue = if (early) item.recognitionDue == item.due || item.recallCooldown > now
                else item.recognitionDue <= now
            val recallDue = if (early) item.recallDue == item.due && item.recallCooldown <= now
                else item.recallDue <= now
            if (recognitionDue) modes += requireNotNull(curriculum.primaryMode(item.id))
            if (recallDue && curriculum.supports(item.id, RootExerciseMode.RECALL)) modes += RootExerciseMode.RECALL
            if (!early && recognitionDue && item.weak == 0 && curriculum.supports(item.id, RootExerciseMode.REVERSE))
                modes += RootExerciseMode.REVERSE
            item.id to modes
        }
        val steps = mutableListOf<RootLessonStep>()
        // One review pass, then introductions, then independent practice. The word
        // IDs remain the only assessment targets even when an intro groups words.
        val firstReview = old.mapNotNull { r -> reviewModes.getValue(r.id).firstOrNull()?.let { RootLessonStep.Exercise(r.id, it) } }
        appendInterleaved(steps, firstReview)
        steps.addAll(introductions)
        appendInterleaved(steps, selectedNew.map { RootLessonStep.Exercise(it, requireNotNull(curriculum.primaryMode(it))) })
        val extraReview = old.flatMap { r -> reviewModes.getValue(r.id).drop(1).map { RootLessonStep.Exercise(r.id, it) } }
        val extraNew = selectedNew.mapNotNull { id ->
            val mode = when {
                curriculum.supports(id, RootExerciseMode.REVERSE) -> RootExerciseMode.REVERSE
                curriculum.supports(id, RootExerciseMode.RECALL) -> RootExerciseMode.RECALL
                else -> null
            }
            mode?.let { RootLessonStep.Exercise(id, it) }
        }
        appendInterleaved(steps, extraReview + extraNew)
        return RootLessonPlan(steps, early).also { check(it.validFor(curriculum)) }
    }

    private fun <T> promoteWithin(items: List<T>, focus: Set<String>, limit: Int, id: (T) -> String): List<T> {
        val promoted = items.filter { id(it) in focus }.take(limit)
        val remaining = items.filterNot { it in promoted }.toMutableList()
        promoted.forEachIndexed { i, item -> remaining.add(minOf(1 + 2 * i, remaining.size), item) }
        return remaining
    }

    private fun selectNew(
        curriculum: RootCurriculum, fresh: Set<String>, exposed: Set<String>,
        band: Int, limit: Int, focus: Set<String>,
    ): List<String> {
        if (limit == 0) return emptyList()
        val lower = fresh.filter { curriculum.bands.getValue(it) <= band }.toMutableList()
        val probes = if (band < 6 && limit >= 2) fresh.filter { curriculum.bands.getValue(it) == band + 1 }.sorted()
            else emptyList()
        // A probe never jumps more than one band or consumes the only new-word slot.
        val probe = probes.firstOrNull()
        val normalLimit = limit - if (probe != null) 1 else 0
        val chosen = mutableListOf<String>()
        fun related(id: String): Boolean = curriculum.families.any { family ->
            id in family.primaryWords && family.primaryWords.any { it in chosen } &&
                (family.anchorId == id || family.anchorId in chosen || family.anchorId in exposed)
        }
        repeat(normalLimit) {
            if (lower.isNotEmpty()) {
                val best = lower.minWithOrNull(compareBy<String> { band - curriculum.bands.getValue(it) }
                    .thenBy { if (related(it)) 0 else 1 }.thenBy { it })!!
                chosen += best
                lower.remove(best)
            }
        }
        // Admit at most one additional story priority by replacing a normal target,
        // never by expanding the budget or exceeding the current band.
        if (chosen.isNotEmpty() && chosen.none { it in focus } && probe !in focus) {
            lower.filter { it in focus }.minWithOrNull(compareBy<String> {
                band - curriculum.bands.getValue(it)
            }.thenBy { it })?.let { chosen[chosen.lastIndex] = it }
        }
        if (probe != null) chosen += probe
        return chosen
    }

    private fun pack(curriculum: RootCurriculum, selected: List<String>, exposed: Set<String>, band: Int): List<RootLessonStep.Introduction> {
        val pending = selected.toMutableSet()
        val result = mutableListOf<RootLessonStep.Introduction>()
        for (id in selected) {
            if (id !in pending) continue
            val family = curriculum.families.filter { candidate ->
                id in candidate.primaryWords &&
                    (candidate.anchorId in pending || candidate.anchorId in exposed) &&
                    curriculum.bands.getValue(candidate.anchorId) <= (band + 1).coerceAtMost(6) &&
                    (candidate.anchorId in pending || candidate.primaryIds.any { it in pending })
            }.sortedWith(compareBy<RootFamily> { if (it.anchorId == id) 0 else 1 }
                .thenBy { it.presentationId }).firstOrNull()
            if (family == null) {
                result += RootLessonStep.Introduction("word-" + id, listOf(id), listOf(id))
                pending.remove(id)
            } else {
                val targets = family.primaryWords.filter { it in pending }
                val visible = family.primaryWords.filter { it == family.anchorId || it in targets }
                result += RootLessonStep.Introduction(family.presentationId, targets, visible)
                pending.removeAll(targets.toSet())
            }
        }
        // Extensions deliberately use standalone presentations until their shared
        // scene is approved. They remain eligible as independent targets.
        return result
    }

    private fun appendInterleaved(steps: MutableList<RootLessonStep>, incoming: List<RootLessonStep.Exercise>) {
        val remaining = incoming.toMutableList()
        while (remaining.isNotEmpty()) {
            val previous = steps.lastOrNull()
            val lastIds = when (previous) {
                is RootLessonStep.Exercise -> setOf(previous.wordId)
                is RootLessonStep.Introduction -> previous.targetIds.toSet()
                null -> emptySet()
            }
            val next = remaining.indexOfFirst { it.wordId !in lastIds }
            steps += remaining.removeAt(if (next >= 0) next else 0)
        }
    }
}

/** Version 2 is deliberately incompatible with legacy word:mode queues.
 * Integration must resume v1 using its existing codec; never reinterpret it.
 */
internal object RootLessonQueueCodec {
    private const val VERSION = "root-lesson-v2"
    fun encode(plan: RootLessonPlan): String = buildList {
        add(VERSION + "|" + if (plan.earlyPractice) "1" else "0")
        plan.steps.forEach { step ->
            add(when (step) {
                is RootLessonStep.Introduction -> listOf("I", step.presentationId,
                    step.targetIds.joinToString(","), step.visibleIds.joinToString(",")).joinToString("|")
                is RootLessonStep.Exercise -> listOf("E", step.wordId, step.mode.name).joinToString("|")
            })
        }
    }.joinToString("\n")

    fun decode(text: String, curriculum: RootCurriculum): RootLessonPlan? = try {
        val lines = text.split('\n')
        val header = lines.first().split('|')
        require(header.size == 2 && header[0] == VERSION && header[1] in setOf("0", "1"))
        val steps = lines.drop(1).map { line ->
            val p = line.split('|')
            when (p.first()) {
                "I" -> { require(p.size == 4); RootLessonStep.Introduction(p[1], p[2].split(','), p[3].split(',')) }
                "E" -> { require(p.size == 3); RootLessonStep.Exercise(p[1], RootExerciseMode.valueOf(p[2])) }
                else -> throw IllegalArgumentException("Unknown root lesson step")
            }
        }
        RootLessonPlan(steps, header[1] == "1").takeIf { it.validFor(curriculum) }
    } catch (_: IllegalArgumentException) { null }
}
