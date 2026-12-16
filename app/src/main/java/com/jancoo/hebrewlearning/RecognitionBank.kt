package com.jancoo.hebrewlearning

import com.jancoo.hebrewlearning.data.VocabularyEntry

/** Editorial distractor mapping, keyed by stable vocabulary IDs, independent of order.
 * Full dictionary translations are retained. Independent native-speaker review pending. */
internal object RecognitionBank {
    private val distractors = mapOf(
        1 to intArrayOf(155, 156), 2 to intArrayOf(184, 185), 3 to intArrayOf(82, 83), 4 to intArrayOf(5, 6), 5 to intArrayOf(6, 7), 6 to intArrayOf(7, 8), 7 to intArrayOf(8, 9), 8 to intArrayOf(9, 4), 9 to intArrayOf(4, 5), 10 to intArrayOf(11, 12),
        11 to intArrayOf(12, 13), 12 to intArrayOf(13, 14), 13 to intArrayOf(14, 15), 14 to intArrayOf(15, 16), 15 to intArrayOf(16, 10), 16 to intArrayOf(10, 11), 17 to intArrayOf(18, 19), 18 to intArrayOf(19, 20), 19 to intArrayOf(20, 21), 20 to intArrayOf(21, 22),
        21 to intArrayOf(22, 23), 22 to intArrayOf(23, 17), 23 to intArrayOf(17, 18), 24 to intArrayOf(29, 31), 25 to intArrayOf(28, 33), 26 to intArrayOf(29, 32), 27 to intArrayOf(28, 31), 28 to intArrayOf(29, 31), 29 to intArrayOf(28, 31), 30 to intArrayOf(28, 33),
        31 to intArrayOf(29, 32), 32 to intArrayOf(24, 28), 33 to intArrayOf(28, 29), 34 to intArrayOf(35, 36), 35 to intArrayOf(36, 39), 36 to intArrayOf(35, 38), 37 to intArrayOf(36, 38), 38 to intArrayOf(35, 36), 39 to intArrayOf(35, 36), 40 to intArrayOf(41, 43),
        41 to intArrayOf(43, 48), 42 to intArrayOf(45, 47), 43 to intArrayOf(46, 48), 44 to intArrayOf(46, 48), 45 to intArrayOf(47, 49), 46 to intArrayOf(43, 48), 47 to intArrayOf(45, 50), 48 to intArrayOf(41, 46), 49 to intArrayOf(45, 47), 50 to intArrayOf(45, 51),
        51 to intArrayOf(45, 47), 52 to intArrayOf(54, 56), 53 to intArrayOf(55, 57), 54 to intArrayOf(52, 56), 55 to intArrayOf(56, 57), 56 to intArrayOf(55, 54), 57 to intArrayOf(55, 56), 58 to intArrayOf(52, 55), 59 to intArrayOf(60, 61), 60 to intArrayOf(59, 62),
        61 to intArrayOf(59, 63), 62 to intArrayOf(60, 63), 63 to intArrayOf(61, 62), 64 to intArrayOf(71, 72), 65 to intArrayOf(66, 71), 66 to intArrayOf(71, 73), 67 to intArrayOf(70, 75), 68 to intArrayOf(74, 76), 69 to intArrayOf(74, 75), 70 to intArrayOf(75, 76),
        71 to intArrayOf(72, 65), 72 to intArrayOf(71, 66), 73 to intArrayOf(71, 72), 74 to intArrayOf(69, 70), 75 to intArrayOf(76, 68), 76 to intArrayOf(75, 69), 77 to intArrayOf(80, 81), 78 to intArrayOf(91, 93), 79 to intArrayOf(87, 88), 80 to intArrayOf(87, 89),
        81 to intArrayOf(87, 88), 82 to intArrayOf(83, 84), 83 to intArrayOf(84, 85), 84 to intArrayOf(85, 86), 85 to intArrayOf(86, 3), 86 to intArrayOf(3, 82), 87 to intArrayOf(88, 81), 88 to intArrayOf(87, 79), 89 to intArrayOf(80, 81), 90 to intArrayOf(92, 94),
        91 to intArrayOf(92, 93), 92 to intArrayOf(91, 94), 93 to intArrayOf(90, 92), 94 to intArrayOf(90, 91), 95 to intArrayOf(97, 99), 96 to intArrayOf(98, 100), 97 to intArrayOf(98, 95), 98 to intArrayOf(97, 96), 99 to intArrayOf(95, 96), 100 to intArrayOf(95, 96),
        101 to intArrayOf(104, 106), 102 to intArrayOf(104, 105), 103 to intArrayOf(101, 106), 104 to intArrayOf(105, 101), 105 to intArrayOf(104, 102), 106 to intArrayOf(101, 103), 107 to intArrayOf(109, 115), 108 to intArrayOf(107, 115), 109 to intArrayOf(112, 115), 110 to intArrayOf(116, 119),
        111 to intArrayOf(107, 115), 112 to intArrayOf(109, 115), 113 to intArrayOf(116, 119), 114 to intArrayOf(120, 122), 115 to intArrayOf(107, 109), 116 to intArrayOf(110, 119), 117 to intArrayOf(110, 119), 118 to intArrayOf(110, 119), 119 to intArrayOf(113, 116), 120 to intArrayOf(114, 122),
        121 to intArrayOf(114, 120), 122 to intArrayOf(120, 121), 123 to intArrayOf(129, 131), 124 to intArrayOf(130, 132), 125 to intArrayOf(137, 139), 126 to intArrayOf(129, 131), 127 to intArrayOf(130, 132), 128 to intArrayOf(137, 140), 129 to intArrayOf(131, 135), 130 to intArrayOf(132, 136),
        131 to intArrayOf(129, 135), 132 to intArrayOf(130, 136), 133 to intArrayOf(129, 135), 134 to intArrayOf(130, 136), 135 to intArrayOf(129, 131), 136 to intArrayOf(130, 132), 137 to intArrayOf(138, 140), 138 to intArrayOf(139, 140), 139 to intArrayOf(137, 140), 140 to intArrayOf(137, 138),
        141 to intArrayOf(142, 143), 142 to intArrayOf(143, 144), 143 to intArrayOf(144, 145), 144 to intArrayOf(145, 146), 145 to intArrayOf(146, 141), 146 to intArrayOf(141, 142), 147 to intArrayOf(148, 149), 148 to intArrayOf(149, 150), 149 to intArrayOf(150, 151), 150 to intArrayOf(151, 152),
        151 to intArrayOf(152, 147), 152 to intArrayOf(147, 148), 153 to intArrayOf(161, 163), 154 to intArrayOf(162, 163), 155 to intArrayOf(156, 157), 156 to intArrayOf(157, 158), 157 to intArrayOf(158, 159), 158 to intArrayOf(159, 1), 159 to intArrayOf(1, 155), 160 to intArrayOf(161, 162),
        161 to intArrayOf(162, 163), 162 to intArrayOf(163, 153), 163 to intArrayOf(153, 154), 164 to intArrayOf(165, 166), 165 to intArrayOf(166, 167), 166 to intArrayOf(167, 168), 167 to intArrayOf(168, 169), 168 to intArrayOf(169, 164), 169 to intArrayOf(164, 165), 170 to intArrayOf(171, 175),
        171 to intArrayOf(175, 176), 172 to intArrayOf(173, 174), 173 to intArrayOf(174, 179), 174 to intArrayOf(179, 180), 175 to intArrayOf(176, 177), 176 to intArrayOf(177, 178), 177 to intArrayOf(178, 170), 178 to intArrayOf(170, 171), 179 to intArrayOf(180, 181), 180 to intArrayOf(181, 172),
        181 to intArrayOf(172, 173), 182 to intArrayOf(189, 192), 183 to intArrayOf(189, 190), 184 to intArrayOf(185, 186), 185 to intArrayOf(186, 187), 186 to intArrayOf(187, 188), 187 to intArrayOf(188, 2), 188 to intArrayOf(2, 184), 189 to intArrayOf(190, 191), 190 to intArrayOf(189, 183),
        191 to intArrayOf(183, 189), 192 to intArrayOf(182, 183), 193 to intArrayOf(194, 196), 194 to intArrayOf(193, 197), 195 to intArrayOf(200, 202), 196 to intArrayOf(197, 198), 197 to intArrayOf(198, 199), 198 to intArrayOf(199, 193), 199 to intArrayOf(193, 194), 200 to intArrayOf(201, 202),
        201 to intArrayOf(202, 203), 202 to intArrayOf(203, 210), 203 to intArrayOf(210, 195), 204 to intArrayOf(205, 206), 205 to intArrayOf(206, 207), 206 to intArrayOf(207, 208), 207 to intArrayOf(208, 209), 208 to intArrayOf(209, 204), 209 to intArrayOf(204, 205), 210 to intArrayOf(201, 200),
        211 to intArrayOf(213, 216), 212 to intArrayOf(214, 216), 213 to intArrayOf(211, 216), 214 to intArrayOf(212, 216), 215 to intArrayOf(213, 216), 216 to intArrayOf(211, 213), 217 to intArrayOf(219, 223), 218 to intArrayOf(224, 229), 219 to intArrayOf(222, 223), 220 to intArrayOf(217, 223),
        221 to intArrayOf(217, 223), 222 to intArrayOf(219, 220), 223 to intArrayOf(217, 219), 224 to intArrayOf(228, 229), 225 to intArrayOf(218, 229), 226 to intArrayOf(232, 234), 227 to intArrayOf(224, 229), 228 to intArrayOf(218, 225), 229 to intArrayOf(218, 225), 230 to intArrayOf(233, 234),
        231 to intArrayOf(233, 234), 232 to intArrayOf(233, 234), 233 to intArrayOf(230, 234), 234 to intArrayOf(230, 233), 235 to intArrayOf(237, 239), 236 to intArrayOf(235, 237), 237 to intArrayOf(235, 240), 238 to intArrayOf(235, 237), 239 to intArrayOf(235, 237), 240 to intArrayOf(235, 237),
        241 to intArrayOf(242, 243), 242 to intArrayOf(243, 244), 243 to intArrayOf(244, 245), 244 to intArrayOf(245, 246), 245 to intArrayOf(246, 241), 246 to intArrayOf(241, 242), 247 to intArrayOf(248, 249), 248 to intArrayOf(249, 250), 249 to intArrayOf(250, 251), 250 to intArrayOf(251, 247),
        251 to intArrayOf(247, 248), 252 to intArrayOf(253, 254), 253 to intArrayOf(254, 255), 254 to intArrayOf(255, 256), 255 to intArrayOf(256, 252), 256 to intArrayOf(252, 253), 257 to intArrayOf(258, 259), 258 to intArrayOf(259, 260), 259 to intArrayOf(260, 261), 260 to intArrayOf(261, 257),
        261 to intArrayOf(257, 258), 262 to intArrayOf(263, 264), 263 to intArrayOf(264, 265), 264 to intArrayOf(265, 266), 265 to intArrayOf(262, 263), 266 to intArrayOf(263, 264), 267 to intArrayOf(268, 270), 268 to intArrayOf(269, 270), 269 to intArrayOf(268, 270), 270 to intArrayOf(267, 269),
        271 to intArrayOf(273, 275), 272 to intArrayOf(273, 275), 273 to intArrayOf(274, 275), 274 to intArrayOf(273, 275), 275 to intArrayOf(276, 273), 276 to intArrayOf(275, 274), 277 to intArrayOf(278, 282), 278 to intArrayOf(277, 281), 279 to intArrayOf(280, 282), 280 to intArrayOf(279, 281),
        281 to intArrayOf(282, 278), 282 to intArrayOf(281, 277), 283 to intArrayOf(285, 286), 284 to intArrayOf(285, 286), 285 to intArrayOf(284, 287), 286 to intArrayOf(287, 285), 287 to intArrayOf(286, 284), 288 to intArrayOf(284, 287), 289 to intArrayOf(290, 293), 290 to intArrayOf(291, 294),
        291 to intArrayOf(290, 293), 292 to intArrayOf(293, 291), 293 to intArrayOf(292, 290), 294 to intArrayOf(290, 291), 295 to intArrayOf(296, 299), 296 to intArrayOf(295, 300), 297 to intArrayOf(295, 299), 298 to intArrayOf(295, 299), 299 to intArrayOf(295, 296), 300 to intArrayOf(295, 296)
    )

    private fun id(number: Int) = "he-" + number.toString().padStart(3, '0')

    fun questions(entries: List<VocabularyEntry>): Map<String, PlacementQuestion> {
        val byId = entries.associateBy { it.id }
        return buildMap {
            for ((number, alternatives) in distractors) {
                val entry = byId[id(number)] ?: continue
                val wrong = alternatives.asIterable().mapNotNull { byId[id(it)]?.translation }
                val options = listOf(entry.translation) + wrong
                if (options.size == 3 && options.distinct().size == 3 && options.none { it.isBlank() }) {
                    put(entry.id, PlacementQuestion(entry.id, options, 0))
                }
            }
        }
    }
}
