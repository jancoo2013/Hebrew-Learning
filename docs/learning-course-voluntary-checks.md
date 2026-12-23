# Learning course: voluntary knowledge checks (owner decision, 2026-12-23)

- After selecting “Совсем не знаю” and skipping placement, immediately open the first learning lesson. Other levels use the same lesson/check flow; their starting difficulty determines selection of new words.
- A lesson contains five distinct new eligible words (or the remaining smaller number if the catalog/category is exhausted). Translation is visible immediately; left swipe advances, right swipe revisits. Familiar related words can be context, but do not count as new lesson words.
- Completing the lesson does not launch a test. The completion screen offers “Следующий урок” and “Проверка знаний”. Neither check nor skipping it is compulsory.
- Record completed words, per-scope lesson position, and pending words in the persistent course store. Preserve earlier exposure and evidence history. Old mixed lesson queues remain stored but are not automatically resumed as forced assessments.
- The optional check uses only the pending studied words from completed lessons, or previously studied words for an explicitly requested review when no pending words remain. Its target list is frozen on start. Three completed lessons of five words without checking yield 15 targets, one question per word, recognition or eligible spoken recall. No questions about new/unseen words, no automatic transition into a check.
- The completed check clears only its own pending snapshot. If interrupted, resume the saved quiz/cursor and do not duplicate history receipts.
- This is a source-code and test specification. APK assembly requires a separate owner instruction.
