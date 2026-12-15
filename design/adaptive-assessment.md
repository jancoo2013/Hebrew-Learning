# HEB-04 — Adaptive assessment design

## Owner decisions (2026-12-15)
- One user-facing assessment mode, «Проверка», not a menu of exercise types. The system autonomously adapts exercise selection to learning progress.
- Reuse learning cards and illustrations. Hide explanations and the target Hebrew word before answering whenever the exercise tests recall.
- First hint: play the target Hebrew word aloud. Second hint: reveal the Hebrew word on the card, with niqqud and optionally Russian transcription. No third hint level. Replaying audio after reveal is not a new hint level.
- An image-only prompt must communicate the intended concept unambiguously without a label. Ambiguous illustrations must be revised or excluded from image-only assessment.
- Approved initial visual direction: clean 2D illustrations, depth and restrained shadows where appropriate, existing category palette; full application design, not only cards.

## Proposed behavior (pending implementation approval)
- Keep «Обучение», «Проверка», «Словарь», «Настройки» as the simple primary navigation.
- Assessment chooses among image-to-Hebrew, Russian-to-Hebrew, Hebrew-to-meaning, listening comprehension and contextual phrase recall internally. These are not separate menu items.
- For words that cannot reliably be represented by a standalone image, use a short text/context prompt or another compatible exercise. Do not penalize a legitimate interpretation of an ambiguous picture.
- Use voice-first Hebrew answers when verified offline recognition is available. Otherwise provide a no-keyboard alternative, such as self-assessment after revealing the answer or choice-based comprehension; distinguish self-report/recognition from unaided recall.
- Microphone starts only on explicit user action. Never silently fall back to cloud. HEB-07A remains the separate feasibility gate.
- If speech recognition is uncertain, request a retry without marking the word wrong. Track speech failures separately from knowledge errors.
- When audio is the answer itself, hint 1 is assisted recall, not a successful unaided answer. Hint 2 is a revealed answer, not a knowledge success. Neither advances unaided mastery. Keep hints and skip outcomes separate; do not confuse technical audio unavailability with learner errors.
- If the requested exercise already presents the target audio or text, adapt the exercise/hint availability; do not count an already-visible answer as a newly used hint. Exact UX requires owner approval.

## Proposed adaptive algorithm
- Store local history per stable word ID and skill: unaided recall, recognition/comprehension, and contextual use. Include time, result, hint level, and prompt type; do not store audio.
- Prioritize due reviews, recent unaided errors, hinted answers and weak skills; interleave previously mastered words and a limited number of new words.
- Avoid immediate repeats unless a correction is pedagogically useful. Increase review intervals after repeated independent success, shorten after errors and hints. Never increase mastery from multiple-choice or revealed answers as if they were unaided recall.
- Choose only eligible prompt types (asset approved, audio/recognition available, meaning sufficiently constrained). Never precondition ASR on the one expected answer.
- Thresholds, interval schedule and weights are provisional design work, not approved numeric requirements. Validate on actual sessions before tuning.
- Persist progress locally. Do not require internet, account, ads, analytics, or keyboard entry in Hebrew.

## Image acceptance
- Use one intended semantic target; minimize distractors; use natural object colors. No answer text baked into illustration.
- Preliminary eligibility matrix is not a visual validation result. All candidates start unapproved for image-only use.
- Proposed blind check: at least five people independently name the depicted concept without category label, translation or answer. At least four identify the intended meaning, and no plausible recurring alternative remains unresolved. Revise or route to contextual exercise otherwise. This is a proposed small pilot, not a statistically conclusive test.
- Distinguish visual ambiguity from Hebrew synonyms and grammar; retain acceptable answers only after linguistic review.
- Examples: a glass of water may mean glass, water or drink; emphasize the intended target, and test the result. A family scene cannot establish exact speaker-relative relationships such as brother/son without context. Numbers need gender context for a specific Hebrew form.

## Scope
Design/documentation only. No production code, no vocabulary or palette modifications, no audio/model decisions, no CI runs, no merge. Coordinate with HEB-07A after its result.
