package com.jancoo.hebrewlearning

import com.jancoo.hebrewlearning.adaptive.*
import com.jancoo.hebrewlearning.data.VocabularyEntry
import kotlinx.serialization.json.*

/** Loaded and validated with the catalog on the IO dispatcher. */
internal class RootRuntime private constructor(
    val bank: RootQuestionBank,
    val curriculum: RootCurriculum,
) {
    companion object {
        fun parse(bankText: String, familiesText: String, entries: List<VocabularyEntry>,
                  bands: Map<String, Int>): RootRuntime {
            val bank = RootQuestionBank.parse(bankText, entries, bands)
            val cards = Json.parseToJsonElement(familiesText).jsonObject.getValue("cards").jsonArray
            val families = cards.map { raw ->
                val card = raw.jsonObject
                fun string(key: String) = card.getValue(key).jsonPrimitive.content
                fun ids(key: String) = card.getValue(key).jsonArray.map { it.jsonPrimitive.content }
                RootFamily(string("anchor_id"), ids("primary_member_ids"), ids("extension_member_ids"))
                    .also { require(it.presentationId == string("card_id")) }
            }
            require(families.size == 116)
            val curriculum = bank.curriculum(families)
            require(curriculum.eligibleIds == bands.keys)
            return RootRuntime(bank, curriculum)
        }
    }
}

/** New placement uses safe isolated items only; completed legacy placements remain valid. */
internal fun placementQuestions(entries: List<VocabularyEntry>, runtime: RootRuntime?): Map<String, PlacementQuestion> =
    if (runtime == null) RecognitionBank.questions(entries)
    else runtime.bank.items.values.filter { it.mode == RootExerciseMode.FORWARD }.associate {
        it.id to PlacementQuestion(it.id, it.options.map { option -> option.text }, 0)
    }
