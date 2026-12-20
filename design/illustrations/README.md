# HEB illustration inventory

Source: `ad36ff6b54fc251f8a5a043e5b41287aea6d70fb` (successful Android unit-test revision).
This is an editorial inventory, not an application integration or release approval.

Для новых листов открой [шаблон сборки и визуальные эталоны](card-sheet-template/README.md).

## Правило для следующих партий: карточки без иллюстрации

Если значение слова нельзя понятно и однозначно показать одной сценой без подписи, выбираем текстовую карточку. Это относится, например, к «ещё», «только» и похожим словам, смысл которых раскрывается в контексте. Для них не заказываем иллюстрацию и не ставим заглушку.

На текстовой карточке показываем крупное слово на иврите. Ниже идут транскрипция, русский перевод и до двух однокоренных слов, если они есть и их родство подтверждено. При отсутствии однокоренных слов этот блок опускаем.

Применяем правило к следующим партиям. Существующие иллюстрации, карточки и код этим решением не меняем.

## Coverage

- 680 independently reachable word cards + 116 revealed family card variants = 796 presentations. Category study uses the individual word before revealing a family; personal lessons can introduce a primary relative independently. Do not remove standalone coverage just because a word belongs to a family.
- 116 anchor words + 172 distinct primary relatives = 288 distinct words in family displays (290 occurrences); 22 additional extension-only words, 370 outside all families.
- Ten existing word-reference mappings; 670 missing individual word-image mappings. Existing family anchor art is present for he-082 and he-096; the remaining 114 need anchor art. The current family renderer reuses the anchor image. Reusing one anchor image for its individual and family card avoids 116 extra jobs, subject to review of family meaning. The 10 existing reference mappings are not a guarantee that every polysemous sense or family is illustrated.
- The old heb_196.png is not the active apple mapping (heb_r8_apple.webp is). Navigation art and mockups are excluded.
- 57 disjoint candidate reuse groups (141 words, 139 with missing images) are listed in inventory.json. They are proposals, not approved assignments. If all pass visual/semantic review, provision 588 new scenes (one new scene per group, plus all other missing words), rather than 670. Existing drink art may save one more if it passes review. Rejected groups revert to individual scenes. Additional duplicate searches are possible; this is not a proven globally minimal number.
- 31 contextual targets require sense-specific scenes; do not treat equal unpointed Hebrew spelling as equal meaning.
- Current approved learning-card design (2026-12-18): see [learning-card reference](../reference/learning-cards-approved/README.md) and [card-style.json](../card-style.json). Dark app interface, neutral light-gray learning cards, no niqqud or extra sentence panels, no separate root heading, highlight audited root letters inside words. Use clean expressive softly volumetric 2D artwork with breathing room, landscape 4:3 required for new illustrations and non-destructive fitting of existing art. Inventory counts and candidate semantic reuse assignments remain unchanged; no runtime artwork changes here.

## Category and difficulty workload

| Category | Words | Existing | Missing |
|---|---:|---:|---:|
| Общение, местоимения и вопросы | 54 | 1 | 53 |
| Связь слов, предлоги и наречия | 51 | 1 | 50 |
| Основные действия | 66 | 1 | 65 |
| Повседневные действия | 50 | 1 | 49 |
| Люди, тело и здоровье | 64 | 1 | 63 |
| Дом и предметы | 43 | 1 | 42 |
| Еда и напитки | 45 | 1 | 44 |
| Город, работа, услуги и общение | 191 | 1 | 190 |
| Время и числа | 35 | 1 | 34 |
| Качества и состояния | 81 | 1 | 80 |

| Band | Words | Existing | Missing |
|---|---:|---:|---:|
| 1 | 125 | 5 | 120 |
| 2 | 214 | 4 | 210 |
| 3 | 139 | 1 | 138 |
| 4 | 91 | 0 | 91 |
| 5 | 61 | 0 | 61 |
| 6 | 50 | 0 | 50 |

## Production rules

1. Begin with band 1 (120 missing word mappings); next-band probes make a full band-1-only image set insufficient for a complete learning release. Prioritize shared scenes by earliest participating band. No automatic claim of full episode coverage.
2. Review proposed shared scenes against every listed sense and family phrase. Use a text-only card when there is no directly recognizable visual equivalent, including grammatical concepts that require sentence context. Shared art is unsuitable as an isolated scored image-to-word prompt where it has several correct answers.
3. Record final asset path, approved word IDs and family coverage separately; do not overload CardReference (which also contains text). Validate all reachable learning presentations, including standalone variants and extensions. Reject blank, placeholder, unrelated, text-embedded or duplicate assets.
4. Independent linguistic and visual approval remains open. Do not mark all artwork complete until every presentation has a semantically approved local asset.
