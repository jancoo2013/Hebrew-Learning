package com.jancoo.hebrewlearning

internal data class CardReference(val image: Int, val niqqud: String, val english: String,
    val example: String, val pronunciation: String, val russian: String, val englishExample: String, val plainExample: String)

// Ten owner-approved visual references from HEB-04, pages 11–12.
// Example text is separate from images; independent linguistic review remains pending.
internal val cardReferences = mapOf(
    "he-028" to CardReference(R.drawable.heb_028, "שָׁלוֹם", "hello", "שָׁלוֹם, מַה שְׁלוֹמְךָ?", "шало́м, ма шломха́?", "Привет, как ты?", "Hello, how are you?", "שלום, מה שלומך?"),
    "he-042" to CardReference(R.drawable.heb_042, "לְיַד", "next to", "הַתִּיק לְיַד הַכִּסֵּא.", "hати́к леяд hакисэ́.", "Сумка рядом со стулом.", "The bag is next to the chair.", "התיק ליד הכיסא."),
    "he-082" to CardReference(R.drawable.heb_082, "לִשְׁתּוֹת", "to drink", "אֲנִי רוֹצֶה לִשְׁתּוֹת מַיִם.", "ани́ роцэ́ лишто́т ма́йим.", "Я хочу пить воду.", "I want to drink water.", "אני רוצה לשתות מים."),
    "he-096" to CardReference(R.drawable.heb_096, "לִכְתּוֹב", "to write", "אֲנִי אוֹהֵב לִכְתּוֹב.", "ани́ оhэ́в лихто́в.", "Я люблю писать.", "I like to write.", "אני אוהב לכתוב."),
    "he-148" to CardReference(R.drawable.heb_148, "שֵׁן", "tooth", "כּוֹאֶבֶת לִי שֵׁן.", "коэ́вэт ли шэн.", "У меня болит зуб.", "I have a toothache.", "כואבת לי שן."),
    "he-163" to CardReference(R.drawable.heb_163, "מַפְתֵּחַ", "key", "אֵיפֹה הַמַּפְתֵּחַ?", "э́йфо hамафтэ́ах?", "Где ключ?", "Where is the key?", "איפה המפתח?"),
    "he-196" to CardReference(R.drawable.heb_r8_apple, "תַּפּוּחַ", "apple", "יֵשׁ לִי תַּפּוּחַ.", "еш ли тапу́ах.", "У меня есть яблоко.", "I have an apple.", "יש לי תפוח."),
    "he-223" to CardReference(R.drawable.heb_223, "אוֹטוֹבּוּס", "bus", "הָאוֹטוֹבּוּס מַגִּיעַ.", "hаото́бус маги́а.", "Автобус подъезжает.", "The bus is arriving.", "האוטובוס מגיע."),
    "he-253" to CardReference(R.drawable.heb_253, "לַיְלָה", "night", "עַכְשָׁו לַיְלָה.", "ахша́в ла́йла.", "Сейчас ночь.", "It is night now.", "עכשיו לילה."),
    "he-289" to CardReference(R.drawable.heb_289, "רֵיק", "empty", "הַבַּקְבּוּק רֵיק.", "hабакбу́к рейк.", "Бутылка пустая.", "The bottle is empty.", "הבקבוק ריק.")
)
