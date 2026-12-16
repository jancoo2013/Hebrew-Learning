package com.jancoo.hebrewlearning

/** Provisional internal bands, not formal ulpan certification. */
internal data class PlacementQuestion(val id: String, val options: List<String>, val correct: Int)
internal data class PlacementResult(val selectedLevel: Int, val correct: Int, val suggestedBand: Int)
internal object Placement {
    val examples = listOf("א · ב · ש", "בית · מים", "אני נוסע לעבודה.", "כשאגיע הביתה, אתקשר אליך.",
        "למרות העיכוב, הצלחנו להגיע בזמן.", "אילו ידענו על השינוי מראש, היינו נערכים אחרת.",
        "משהתברר כי ההחלטה התקבלה בטרם נבחנו השלכותיה, הוחלט לשוב ולדון בה.")
    val labels = listOf("Совсем не знаю", "Алеф", "Бет", "Гимель", "Далет", "Хе", "Вав")
    // Hand-selected recognition items within the existing core, pending linguistic calibration.
    private val bands = listOf(
        listOf(1, 2, 28, 183, 129), listOf(163, 101, 223, 254, 284),
        listOf(115, 44, 234, 286, 210), listOf(107, 112, 231, 266, 293),
        listOf(118, 63, 175, 226, 270), listOf(111, 113, 213, 267, 298))
    // Explicitly distinct distractors; no visual or voice clues.
    private val choices = mapOf(
        1 to listOf("дом", "сарай", "солнце"), 2 to listOf("вода", "хлеб", "чай"),
        28 to listOf("привет", "спасибо", "пожалуйста"), 183 to listOf("хлеб", "молоко", "сыр"), 129 to listOf("мама", "сестра", "дочь"),
        163 to listOf("ключ", "дверь", "окно"), 101 to listOf("ждать", "покупать", "помогать"), 223 to listOf("автобус", "поезд", "машина"), 254 to listOf("утро", "вечер", "ночь"), 284 to listOf("дорогой", "дешёвый", "новый"),
        115 to listOf("помнить", "забывать", "понимать"), 44 to listOf("перед", "после", "внутри"), 234 to listOf("поликлиника", "почта", "магазин"), 286 to listOf("открытый", "закрытый", "пустой"), 210 to listOf("приём пищи", "покупка", "перерыв"),
        107 to listOf("использовать", "выбирать", "показывать"), 112 to listOf("оставаться", "прибывать", "выходить"), 231 to listOf("счёт", "адрес", "билет"), 266 to listOf("мгновение", "неделя", "год"), 293 to listOf("грустный", "голодный", "радостный"),
        118 to listOf("быть знакомым", "забывать", "показывать"), 63 to listOf("поэтому", "иногда", "всегда"), 175 to listOf("стирка", "обувь", "мыло"), 226 to listOf("путь", "остановка", "здание"), 270 to listOf("свобода", "работа", "вопрос"),
        111 to listOf("переходить", "оставаться", "приносить"), 113 to listOf("проживать", "вставать", "писать"), 213 to listOf("государство", "улица", "магазин"), 267 to listOf("однажды", "всегда", "сейчас"), 298 to listOf("способен", "уставший", "голодный"))
    fun questions(level: Int): List<PlacementQuestion> {
        require(level in 1..6)
        return bands[level - 1].mapIndexed { index, number ->
            val raw = choices.getValue(number)
            val correct = (index + level) % 3
            val options = raw.drop(1).toMutableList().apply { add(correct, raw[0]) }
            PlacementQuestion("he-" + number.toString().padStart(3, '0'), options, correct)
        }
    }
    fun preferredIds(band: Int): Set<String> = if (band in 1..6) questions(band).map { it.id }.toSet() else emptySet()
    fun result(level: Int, correct: Int): PlacementResult {
        require(level in 0..6 && correct in 0..5)
        return PlacementResult(level, correct, if (level == 0) 0 else when (correct) {
            0, 1 -> (level - 1).coerceAtLeast(1)
            4, 5 -> (level + 1).coerceAtMost(6)
            else -> level
        })
    }
}
