package com.jancoo.hebrewlearning

/** Provisional internal bands, not formal ulpan certification. */
internal data class PlacementQuestion(val id: String, val options: List<String>, val correct: Int)
internal data class PlacementResult(val selectedLevel: Int, val correct: Int, val suggestedBand: Int)
internal object Placement {
    // Ten interchangeable, indicative examples per level. Not formal proficiency descriptors.
    val examplePools = listOf(
        listOf("א · ב · ש", "מ · ל · ת", "ד · ר · ה", "ג · נ · ו", "כ · פ · ס", "ח · י · ע", "ק · צ · ז", "ב · מ · ר", "ש · כ · נ", "א · ל · ד"),
        listOf("בית · מים", "אבא · אמא", "לחם · חלב", "יום · לילה", "ספר · דלת", "שלום · תודה", "ילד · ילדה", "שמש · ים", "כוס · שולחן", "חתול · כלב"),
        listOf("אני נוסע לעבודה.", "היום אני בבית.", "איפה תחנת האוטובוס?", "אני רוצה לשתות מים.", "מחר אנחנו הולכים לחנות.", "יש לי ספר חדש.", "היא גרה ליד הים.", "הוא קונה לחם בבוקר.", "אני לומד עברית כל יום.", "הילדים משחקים בחוץ."),
        listOf("כשאגיע הביתה, אתקשר אליך.", "אם יהיה לי זמן, אבוא לבקר.", "לא ידעתי שהחנות סגורה.", "אני מחפש דירה שקרובה לעבודה.", "לפני שיצאתי מהבית, הכנתי קפה.", "ביקשתי ממנו לחכות ליד הכניסה.", "כשהאוטובוס הגיע, כבר הייתי בתחנה.", "אחרי שסיימנו לעבוד, הלכנו הביתה.", "היא אמרה שתגיע קצת יותר מאוחר.", "אני לא זוכר איפה שמתי את המפתח."),
        listOf("למרות העיכוב, הצלחנו להגיע בזמן.", "אף על פי שהיה קר, החלטנו לצאת לטיול.", "במקום לחכות לאוטובוס, העדפנו ללכת ברגל.", "כדי להימנע מאי הבנות, כדאי להסביר את הדברים מראש.", "מאחר שלא קיבלתי תשובה, פניתי שוב למשרד.", "מתברר שהבעיה הייתה מורכבת יותר מכפי שחשבנו.", "כל עוד לא התקבלה החלטה, נמשיך לעבוד כרגיל.", "בזכות העזרה שקיבלנו, הצלחנו להשלים את המשימה.", "על אף הקשיים, היא לא ויתרה על התוכנית.", "לאחר שבדקנו את האפשרויות, בחרנו בפתרון המתאים ביותר."),
        listOf("אילו ידענו על השינוי מראש, היינו נערכים אחרת.", "לולא הגשם, היינו ממשיכים בדרכנו כמתוכנן.", "ייתכן שהיינו נמנעים מהטעות אילו הקפדנו על ההנחיות.", "אין זה מובן מאליו שההסכמה תוביל לפתרון הבעיה.", "ככל שמתבררים פרטים נוספים, גוברת המודעות לקושי.", "גם אם ההצעה תתקבל, יידרש זמן כדי ליישמה.", "ההחלטה התקבלה מתוך הבנה שהמצב עשוי להשתנות.", "אילולא התערבותו, ספק אם היינו מגיעים להסכמה.", "מן הראוי לבחון את ההשלכות בטרם נקבל החלטה סופית.", "אין די בהצהרת כוונות כדי להבטיח שהשינוי אכן יתרחש."),
        listOf("משהתברר כי ההחלטה התקבלה בטרם נבחנו השלכותיה, הוחלט לשוב ולדון בה.", "משנוכחו כי ההנחות שעליהן התבססה התוכנית אינן תקפות עוד, נאלצו לגבש חלופה.", "אף שאין חולק על חשיבות המהלך, טרם הוכח כי תועלתו מצדיקה את העלויות הכרוכות בו.", "אין לראות בהיעדר ראיות חותכות משום אישוש לטענה ההפוכה.", "לנוכח הפער בין הכוונות המוצהרות לבין הביצוע בפועל, נדרשת בחינה מחודשת של סדרי העדיפויות.", "ברי כי יישום ההמלצות מותנה בהקצאת המשאבים הנדרשים ובתיאום בין הגורמים המעורבים.", "ככל שהדיון מתמשך, מתחדדת ההבחנה בין הנחות היסוד לבין המסקנות הנגזרות מהן.", "אין באמור כדי לגרוע מן הצורך לבחון כל מקרה לגופו, בהתחשב בנסיבותיו הייחודיות.", "חרף ההסתייגויות שהועלו, גברה ההכרה בכך שאין מנוס מבחינתן של דרכי פעולה חלופיות.", "משעה שנקבע כי הממצאים אינם מאפשרים להסיק מסקנה חד משמעית, הומלץ להרחיב את היקף הבדיקה.")
    )

    fun newExampleIndices(previous: IntArray? = null, random: kotlin.random.Random = kotlin.random.Random.Default): IntArray {
        return IntArray(examplePools.size) { level ->
            val size = examplePools[level].size
            val old = previous?.getOrNull(level)
            if (old != null && old in 0 until size) {
                val next = random.nextInt(size - 1)
                if (next >= old) next + 1 else next
            } else random.nextInt(size)
        }
    }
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
