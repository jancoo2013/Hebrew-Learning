package com.jancoo.hebrewlearning

import com.jancoo.hebrewlearning.data.VocabularyEntry

/** Conservative editorial allow-list for context-free Russian-to-Hebrew prompts.
 * Other words stay in recognition until contextual prompts are reviewed.
 * A matching ASR transcript still does not establish pronunciation mastery. */
internal object SpokenPromptEligibility {
    private val numbers = setOf(
        1, 2, 29,
        71, 72, 75, 76, 82, 83, 85, 86, 91, 92, 96, 97, 98, 99, 101, 102, 103, 106, 115, 116, 121,
        127, 128, 129, 130, 131, 133, 134, 137, 138, 140, 141, 142, 143, 144, 145, 146, 147, 148, 149, 150, 151, 152,
        153, 154, 155, 156, 157, 158, 159, 160, 162, 163, 164, 165, 166, 167, 168, 170, 173, 176, 177, 178, 180, 181,
        182, 183, 184, 185, 186, 187, 188, 189, 190, 192, 193, 196, 197, 198, 199, 200, 202, 203, 205, 206, 207, 208, 209,
        211, 212, 216, 217, 218, 219, 223, 224, 225, 230, 232, 234, 235, 237, 238, 239, 240,
        252, 253, 254, 255, 256, 257, 258, 259, 260, 261, 262, 263, 264,
        272, 273, 274, 275, 278, 281, 282, 283, 284, 285, 286, 287, 288, 289, 290, 291, 292, 293, 294, 295, 296
    )
    private val ids = numbers.map { "he-" + it.toString().padStart(3, '0') }.toSet()
    fun ids(entries: List<VocabularyEntry>): Set<String> = entries.filter {
        it.id in ids && it.translation.isNotBlank() && ';' !in it.translation
    }.map { it.id }.toSet()
}
