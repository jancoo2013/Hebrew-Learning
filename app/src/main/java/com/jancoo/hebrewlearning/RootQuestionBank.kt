package com.jancoo.hebrewlearning

import com.jancoo.hebrewlearning.adaptive.RootCapabilities
import com.jancoo.hebrewlearning.adaptive.RootCurriculum
import com.jancoo.hebrewlearning.adaptive.RootExerciseMode
import com.jancoo.hebrewlearning.adaptive.RootFamily
import com.jancoo.hebrewlearning.data.VocabularyEntry
import kotlinx.serialization.json.*
import kotlin.random.Random

internal data class RootBankOption(val id: String, val text: String)

internal data class RootBankItem(
    val id: String,
    val band: Int,
    val mode: RootExerciseMode,
    val prompt: String,
    val targetStart: Int,
    val targetLength: Int,
    val options: List<RootBankOption>,
    val reverse: Boolean,
    val recall: Boolean,
)

/** Highlight only the target range for contextual prompts; no pronunciation, art,
 * translation hints or reference-card assets belong in scored question presentation. */
internal data class RootChoiceQuestion(
    val id: String,
    val mode: RootExerciseMode,
    val prompt: String,
    val targetStart: Int?,
    val targetLength: Int?,
    val options: List<RootBankOption>,
    val correctIndex: Int,
)

/** Candidate 680-sense bank. Pure parser/adapter; no active screen or catalog
 * uses it yet. Invalid or incomplete data fails closed instead of guessing.
 */
internal class RootQuestionBank private constructor(
    val items: Map<String, RootBankItem>,
    private val vocabulary: Map<String, VocabularyEntry>,
    private val bands: Map<String, Int>,
) {
    val contextOnlyIds = items.values.filter { it.mode == RootExerciseMode.CONTEXT_RECOGNITION }
        .map { it.id }.toSet()
    val capabilities = items.mapValues { (_, item) ->
        RootCapabilities(
            forward = item.mode == RootExerciseMode.FORWARD,
            contextualRecognition = item.mode == RootExerciseMode.CONTEXT_RECOGNITION,
            reverse = item.reverse,
            recall = item.recall,
        )
    }

    fun curriculum(families: List<RootFamily>) =
        RootCurriculum(bands, families, capabilities, contextOnlyIds)

    /** Caller must persist seed/session and step, and record evidence by sense ID.
     * Contextual recognition is Skill.RECOGNITION / Prompt.CONTEXT, not grammar.
     */
    fun choice(id: String, mode: RootExerciseMode, seed: Long): RootChoiceQuestion? {
        val item = items[id] ?: return null
        val reverse = mode == RootExerciseMode.REVERSE
        if (reverse && !item.reverse || !reverse && mode != item.mode) return null
        val answers = if (reverse) item.options.map { option ->
            RootBankOption(option.id, vocabulary.getValue(option.id).hebrew)
        } else item.options
        val shuffled = answers.shuffled(Random(seed))
        return RootChoiceQuestion(
            id, mode, if (reverse) vocabulary.getValue(id).translation else item.prompt,
            if (reverse) null else item.targetStart,
            if (reverse) null else item.targetLength,
            shuffled, shuffled.indexOfFirst { it.id == id },
        )
    }

    companion object {
        private val knownHomographs = setOf("he-006", "he-050", "he-369", "he-677", "he-678", "he-680")
        private val pointed = Regex("[\\u0591-\\u05BD\\u05BF\\u05C1\\u05C2\\u05C4\\u05C5\\u05C7]")
        private val expectedIds = (1..680).map { "he-" + it.toString().padStart(3, '0') }.toSet()
        private fun meanings(text: String) = text.lowercase().replace('ё', 'е')
            .split(';').map { it.trim() }
        private fun hebrewLetter(c: Char?) = c != null && c in '\u05D0'..'\u05EA'

        fun parse(text: String, entries: List<VocabularyEntry>, bands: Map<String, Int>): RootQuestionBank {
            val words = entries.associateBy { it.id }
            require(entries.size == 680 && words.keys == expectedIds && bands.keys == expectedIds)
            require(bands.values.all { it in 1..6 })
            require(entries.all { it.hebrew.isNotBlank() && !pointed.containsMatchIn(it.hebrew) && it.translation.isNotBlank() })
            val duplicateSpellings = entries.groupBy { it.hebrew }.values.filter { it.size > 1 }
                .flatten().map { it.id }.toSet()
            val requiredContext = knownHomographs + duplicateSpellings
            val allowedRecall = SpokenPromptEligibility.ids(entries)
            val root = Json.parseToJsonElement(text).jsonObject
            require(root.number("schema_version") == 2 && root.number("entry_count") == 680)
            require(root.string("language") == "he" && root.string("translation_language") == "ru")
            val records = root.array("entries")
            require(records.size == 680)
            val questions = linkedMapOf<String, RootBankItem>()
            records.forEach { record ->
                val obj = record.jsonObject
                val id = obj.string("id")
                val word = requireNotNull(words[id])
                val band = obj.number("band")
                require(band == bands[id])
                val mode = when (obj.string("mode")) {
                    "forward" -> RootExerciseMode.FORWARD
                    "context_recognition" -> RootExerciseMode.CONTEXT_RECOGNITION
                    else -> throw IllegalArgumentException("Unsupported question mode")
                }
                val contextual = mode == RootExerciseMode.CONTEXT_RECOGNITION
                require(id !in requiredContext || contextual)
                val prompt = obj.string("prompt")
                val start = obj.number("target_start")
                val length = obj.number("target_length")
                require(!pointed.containsMatchIn(prompt) && length == word.hebrew.length)
                require(start >= 0 && start <= prompt.length - length)
                val end = start + length
                require(prompt.substring(start, end) == word.hebrew)
                require(!hebrewLetter(prompt.getOrNull(start - 1)) && !hebrewLetter(prompt.getOrNull(end)))
                require(if (contextual) prompt != word.hebrew else prompt == word.hebrew && start == 0)
                val options = obj.array("options").map { option ->
                    val value = option.jsonObject
                    val optionId = value.string("id")
                    val translation = value.string("text")
                    val canonical = requireNotNull(words[optionId]).translation
                    // Only the correct contextual option may narrow a multi-sense
                    // translation to an explicitly existing dictionary gloss.
                    if (contextual && optionId == id) {
                        require(meanings(canonical).containsAll(meanings(translation)))
                    } else require(translation == canonical)
                    RootBankOption(optionId, translation)
                }
                require(options.size == 3 && options.map { it.id }.distinct().size == 3)
                require(obj.number("correct_option_index") == 0 && options.first().id == id)
                val senses = options.flatMap { meanings(it.text) }
                require(senses.none { it.isBlank() } && senses.distinct().size == senses.size)
                val reverse = obj.flag("reverse")
                val recall = obj.flag("recall")
                require(!contextual || (!reverse && !recall))
                require(!recall || id in allowedRecall)
                if (reverse) require(options.map { words.getValue(it.id).hebrew }.distinct().size == 3)
                val question = RootBankItem(id, band, mode, prompt, start, length, options, reverse, recall)
                require(questions.put(id, question) == null)
            }
            require(questions.keys == expectedIds)
            val contextIds = questions.values.filter { it.mode == RootExerciseMode.CONTEXT_RECOGNITION }.map { it.id }.toSet()
            require(questions.values.filter { it.reverse }.all { q -> q.options.none { it.id in contextIds } })
            val counts = root["counts"]?.jsonObject ?: throw IllegalArgumentException("Missing bank counts")
            require(counts.number("forward") == questions.size - contextIds.size)
            require(counts.number("context_recognition") == contextIds.size)
            require(counts.number("reverse") == questions.values.count { it.reverse })
            require(counts.number("recall") == questions.values.count { it.recall })
            return RootQuestionBank(questions.toMap(), words, bands.toMap())
        }

        private fun JsonObject.primitive(key: String): JsonPrimitive =
            requireNotNull(this[key] as? JsonPrimitive)
        private fun JsonObject.string(key: String): String =
            primitive(key).let { require(it.isString && it.content.isNotBlank()); it.content }
        private fun JsonObject.number(key: String): Int =
            primitive(key).let { require(!it.isString); requireNotNull(it.intOrNull) }
        private fun JsonObject.flag(key: String): Boolean =
            primitive(key).let { require(!it.isString); requireNotNull(it.booleanOrNull) }
        private fun JsonObject.array(key: String): JsonArray = requireNotNull(this[key] as? JsonArray)
    }
}
