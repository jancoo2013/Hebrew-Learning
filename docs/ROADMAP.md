# Hebrew Learning — Development roadmap

Updated: 2026-12-21. Planning document only; not authorization to implement future stages. Preserve accepted task identifiers and existing vocabulary IDs. Sequence below is proposed and may be refined after device testing.

## Ближайшая задача: нулевой уровень — алфавит и звуки (решение владельца, 2026-12-28, UTC+02)

Статус: **согласовано для планирования**, не реализовано. До начала изучения слов подготовить необязательный для остальных уровней вводный блок для тех, кто выбирает «Совсем не знаю иврит» (нулевой уровень); без обязательного входного теста. Не сбрасывать текущий прогресс.

- Создать отдельные карточки 22 букв иврита и пяти конечных форм (ך, ם, ן, ף, ץ). На карточке: крупная буква, название по-русски, кнопка прослушивания названия и звука, краткое объяснение произношения и несколько простых реальных слов с офлайн-озвучкой. Предусмотреть словарь букв для повторения в любое время.
- Учить современному повседневному письму: **без огласовок (никуд)**, без заданий на точки и без обязательного изучения их системы. Это актуальное решение заменяет прежнее предложение показывать огласовки в подсказке. Объяснять чтение на примерах обычного письма с аудио и русской транскрипцией; не утверждать, что каждой букве соответствует один звук или что незнакомое слово всегда однозначно читается.
- Особо объяснить א (алеф): в современной речи часто не слышен как самостоятельный согласный, произношение зависит от слова; не учить его как русскую «а». Примеры озвучить. Разобрать также буквы с несколькими звуковыми вариантами и конечные формы без отдельного курса огласовок.
- **Транскрипция:** латинская `h` для произносимого ה (лёгкий выдох, не русское «х»); кириллическая `х` для соответствующих звуков ח и כ/ך. Например, `hа-рамзор` для הרמזור, но «эйх» для איך. Проверить словарь, фразы и будущие диалоги на систематическое смешение этих звуков; обеспечить единый стандарт и пояснение для русскоязычного ученика.
- Методика: короткие группы букв и сразу знакомые слова, звук доступен по нажатию. Не требовать заучивания всего алфавита ради допуска к изучению слов. Проверить на Galaxy A55 озвучку, разборчивость, правильность RTL, отображение без огласовок, возврат к карточкам и полностью офлайн-работу. Лингвистическая проверка произношения обязательна перед массовым расширением.

Следующий шаг: подготовить небольшой набор образцовых карточек (включая א, ה, ח и כ/ך), согласовать способ объяснения звуков и внешний вид, затем интегрировать нулевой блок. Код, аудио и APK этой записью не изменяются; границу релиза уточнить отдельно.

## Product principles
- Fully autonomous Android learning application: no required internet, accounts, advertisements, analytics, remote servers or paid APIs. For version 1.0, optional external AI practice is initiated and performed by the user outside the application. Optional in-app online AI practice is a separate post-1.0 proposal, subject to explicit approval.
- Primary device: Samsung Galaxy A55. Russian interface, Hebrew RTL support, light/dark themes, approved ten category colors, clean illustrations, depth and restrained shadows.
- Simple navigation: Learning, Assessment, Progress, Settings. The learned-word dictionary is nested inside Progress. One adaptive assessment entry point, not a menu of exercise modes.
- Progression: individual words → word combinations → complete sentences → short interactive dialogues. Increase difficulty based on demonstrated unaided mastery and contextual comprehension, not simply lesson count. Continue reviewing weaker earlier skills.
- No mandatory Hebrew keyboard input. Voice-first answers where offline recognition is verified; non-keyboard fallback if unavailable. Distinguish speech-recognition uncertainty from learning errors.

## Version 1.0 — fixed release boundary (owner agreement, 2026-12-16)

The first release is a finished, usable, fully offline application for learning the existing 300-word Hebrew core. Do not expand this release to accommodate new ideas.

Required for HEB-09 / version 1.0 acceptance:
- All 300 core words have validated learning cards, appropriate illustrations and Hebrew audio playback; preserve stable vocabulary IDs and the approved visual direction.
- First-launch welcome and placement: a visually polished welcome screen with a local illustration and a name field, followed by self-assessment choices “No Hebrew”, Alef (א), Bet (ב), Gimel (ג), Dalet (ד), and “I don't know my level”. Remove He/Vav from the first-launch choices and do not use a single Hebrew sample as proof of level. See HEB-04R4 below for the revised flow.
- Learners selecting “No Hebrew” begin at the start without a mandatory placement quiz. Learners selecting a named level receive a short level-appropriate check (3–5 questions; exact count/rule provisional). Learners unsure of their level receive ten questions of progressively increasing difficulty. Use results only to seed provisional internal difficulty; the existing 300-word core cannot certify an ulpan level. Preserve randomized, unambiguous recognition questions with three translation choices, no answer-revealing illustration/translation/transliteration, and no mandatory voice input. Do not expand the v1.0 vocabulary or remove internal difficulty bands as part of this change.
- Local adaptive learning: assign difficulty to words independently of topic; distinguish recognition, comprehension, independent recall and pronunciation where reliably measurable. Track mistakes and progress, schedule spaced review and adapt subsequent exercises. Recognition uncertainty must not reduce mastery; do not equate ASR transcription with pronunciation assessment.
- Shared difficulty (HEB-06I): allow manual one-band increases/decreases on Assessment without disabling automatic adaptation, and persist the updated difficulty after assessment for use in both Learning and Assessment.
- Offline voice exercises using the existing Zipformer2 INT8 engine and playback of the learner's last recording. Keep model reuse and microphone cleanup improvements. Complete HEB-07H diagnostics/playback and device acceptance, then pause speculative ASR optimization unless a defect blocks the core learning flow.
- Complete, coherent learning, assessment, progress (including the nested learned-word dictionary) and settings screens using the revised HEB-04R visual direction; integrate and verify local progress persistence, accessibility, stability and offline operation on Galaxy A55. No INTERNET permission, account, analytics, advertising or paid API dependency in version 1.0.

Delivery order: finish/accept HEB-07H; return to HEB-04 design (including placement) and HEB-05C UI/cards; integrate HEB-06 adaptive learning and HEB-08 illustrations; complete HEB-09 release acceptance. Preserve existing task IDs and accepted work. Keep language-dependent data separate where practical, but defer the shared-platform refactor and Spanish pilot until after version 1.0.

Scope freeze: any new nonessential feature goes into the future backlog. Only defects, integration gaps and acceptance blockers within the agreed scope may expand current implementation work. Do not start a future feature merely because it is documented. Release 1.0 does not require perfect ASR accuracy or completion of the future backlog.

## Development sequence

| Stage | Scope | Status / dependency |
| --- | --- | --- |
| HEB-01 | 300-word core vocabulary, stable IDs, 10 categories | Completed |
| HEB-02 | Approved category palette and card standard | Completed |
| HEB-03 | Enriched vocabulary, editorial linguistic review | Editorial pass completed; independent native-speaker validation outstanding |
| HEB-05A/B | Android foundation, build, unit tests, lint | Accepted; reported PASS on c72b15d, physical-device test outstanding |
| HEB-04 | Full application visual design, learning and assessment flows, ten reference cards and illustrations | In progress; initial visual direction accepted, final screens and illustrations need approval |
| HEB-07A | Offline Hebrew speech recognition feasibility and diagnostic prototype | Parallel work; no device acceptance assumed |
| HEB-05C | Implement approved app-wide interface and enriched dictionary/card integration | After relevant HEB-04 approvals |
| HEB-06 | Local adaptive learning, review scheduling, progress and word-level assessment | After interface/data foundation; voice integration gated separately |
| HEB-07B | Offline speech recognition integration, Hebrew pronunciation playback and listening exercises | Scope after HEB-07A and Galaxy A55 offline tests; validate playback independently |
| HEB-08 | Complete illustrated core vocabulary; validate image-only prompts | After reference approval; may run in parallel with implementation |
| HEB-09 | Integration, accessibility, regression and offline device tests; first APK/release | After core features meet acceptance criteria |
| HEB-10A (planned) | Hebrew TTS feasibility, 20–30 pilot clips, voice and format selection | After current card work; separate audio workstream |
| HEB-10B (planned) | Resumable mass pronunciation production, linguistic/technical QA and approved local assets | After HEB-10A acceptance |
| HEB-10C (planned) | Offline playback, audio hints and listening exercise integration | After HEB-10B acceptance; audio release gate |
| HEB-10 (proposed) | Expand curriculum from words to contextual word combinations | Future; build on local skill tracking and stable vocabulary IDs |
| HEB-11 (proposed) | Complete sentences, contextual grammar and adaptive progression | Future; after phrase exercises and content validation |
| HEB-12 (proposed) | Optional external AI conversation handoff via clipboard | Future; can precede internal dialogues once meaningful lesson context exists |
| HEB-13 (proposed) | Short offline interactive dialogues inside application | Future; evaluate scripted/branching dialogue first; no cloud dependency or embedded LLM assumed |
| HEB-14 (proposed) | Import Hebrew audio, local transcription and interactive listening practice | Future; after core voice integration; validate long-form recognition and translation separately |

## HEB-04R — Revised visual direction (owner-approved, 2026-12-16)

The owner rejected the implemented flat PDF mockups as visually dull. The newly supplied reference (a colorful Hebrew Learning home screen with Jerusalem's Old City / Western Wall area and the golden Dome of the Rock) is the visual direction, not a literal information architecture or vocabulary specification. It supersedes the earlier PDF's plain surface styling. Pause speculative speech/functional optimization and prioritize the visual redesign. Preserve HEB-06J fixes and existing learning behavior. HEB-06I remains planned, not implicitly authorized by the design work.

- Keep the actual 300-word vocabulary, existing ten category IDs and counts, approved learning-card palette, and four destinations: Learning, Assessment, Progress, Settings. Move the learned-word dictionary inside Progress; retain access to the full catalog as a secondary filter. Do not import the reference's 100-word count, different categories, or Favorites tab. Use real locally stored evidence for progress; never fabricate a percentage or treat recognition as speaking mastery.
- Light theme: lively blue primary accents, warm Jerusalem hero artwork, white/light blue-gray surfaces, colorful category tiles with modest gradients, soft shadows and depth, rounded corners and clear typography. Dark theme: deep blue-charcoal surfaces, coherent colors, restrained localized colored glow, not neon or a simple inversion. Keep sufficient text contrast and accessible touch targets; avoid gratuitous decoration or excessive blank space.
- HEB-04R1 (authorized): redesign Learning home: Jerusalem hero, compact app identity, progress/resume section where supported by real data, two-column colorful category tiles, and visually coherent bottom navigation. Preserve category selection, saved sessions and local progress. Link the home progress card to the Progress tab. Use locally bundled original or appropriately licensed artwork; never fetch an image at runtime. Adapt small screens and large fonts without clipping.
- HEB-04R2 (planned): apply the approved visual language to study cards, first launch, placement, assessment and results, dictionary and settings. Keep existing task interactions, recording/playback, progress and accessibility. Do not alter ASR or adaptation algorithms as part of styling.
- Learning and dictionary cards display Hebrew, Russian transcription where applicable, and Russian translations/examples only. Remove visible English translations and English examples; do not delete underlying reference data unnecessarily.
- Include the HEB-06I difficulty-wheel concept in the Assessment redesign before finalizing its layout. Functional implementation remains a separately tracked HEB-06I task.
- HEB-04R3 (authorized, owner-approved icon concept): replace the four bottom navigation glyphs with colorful rounded-square Android-launcher-inspired icons, subtle depth, soft shadows and restrained dark-theme glow. Learning: blue book with Hebrew alef; Assessment: microphone/check mark on clean yellow (#FFE02B), not orange; Progress: rising chart on green; Settings: dark gear on pale silver. Keep labels visible, selected state distinct, accessible tap areas, and no additional top-level tabs. Replace Dictionary tab with an expanded Progress screen. Show real local counts and category-level coverage, distinguish viewed/tested/confirmed recognition and spoken matches from mastery, and nest the learned-word dictionary (search, filter, detail; preserve access to all 300 words). No fabricated percentages. Keep existing adaptive and speech algorithms unchanged. HEB-06I functional difficulty wheel remains separate.
- Review actual visual previews in both themes before accepting each phase. Preserve offline-only operation and no INTERNET permission. No new APK/CI run without separate owner authorization.

## HEB-04R4 (proposed) — First-launch welcome and revised placement (owner direction, 2026-12-17)

Planned v1.0 refinement of the existing first-launch flow after the current integrated regression work; documentation only, not implementation authorization.

- Add a welcoming illustrated first-launch screen in the approved HEB-04R visual style, with a friendly Russian prompt to enter the learner's name, a text field and a clear Continue action. Store the name locally only; no account, network access or analytics. Proposed usability detail: allow a blank name/skip rather than making personal identification mandatory. Support both themes, keyboard visibility, large fonts and restoration after interruption.
- Replace the existing level-choice screen with six clear choices: «Совсем не знаю иврит», «Алеф (א)», «Бет (ב)», «Гимел (ג)», «Далет (ד)», «Не знаю свой уровень». Do not offer He/Vav in onboarding or duplicate the placement test with sample questions on this screen. Short Russian descriptions may help explain choices without implying a certified proficiency level.
- No Hebrew: skip placement and start at the beginner difficulty.
- Named level: brief check using items appropriate to the selected level; 3–5 questions. Proposed rule to confirm before implementation: three questions when evidence is consistent, extending to five when uncertain; use answers to confirm or adjust provisional starting difficulty, not to rubber-stamp the self-assessment.
- Unknown level: ten distinct questions with progressively increasing difficulty; choose suitable validated material from the existing bank and determine provisional starting difficulty from the pattern of answers, not a single answer or only the total score.
- Keep the existing internal 1–6 difficulty bands and shared adaptive difficulty/wheel independent of the four named onboarding choices. Define and test the mapping before implementation. Later learning evidence may correct the initial estimate in either direction. Do not present the result as a formal ulpan certification or expand the existing 300-word vocabulary.
- Preserve the current initial-test interaction constraints: randomized selection, three Russian translation choices with one unambiguous correct answer, no answer hints or mandatory voice input. Do not display English translations. Do not reset existing learners' history or repeat first-launch onboarding for an existing initialized profile.
- Acceptance: test all six branches, beginner skip, named-level short check and uncertain-level extension if adopted, ten distinct progressively harder items in unknown-level mode, mixed/all-correct/all-incorrect answers, no duplicate/revealed answers, persistence and process restoration, preservation of established learners' progress, shared starting difficulty and subsequent adaptation, both themes, accessibility and offline operation.
- Keep the current regression branch/run unchanged. Update implementation and related regression expectations in a separate authorized task after the current testing stage.

## Adaptive assessment decisions
- Reuse the same learning cards, hiding answers and explanations according to the exercise.
- Choose exercise type automatically based on progress, recall, listening, context and available validated assets.
- Hint 1 plays the target Hebrew word; hint 2 reveals Hebrew spelling with niqqud and optional transcription; no third hint level. Where the prompt already contains the answer modality, adapt hint availability.
- Assisted/revealed answers are not independent mastery. Recognition uncertainty means retry, not a knowledge error.
- Only use image-only prompts when the intended concept is unambiguous without labels. Otherwise use contextual text/audio exercises. Validate illustrations before enabling them for assessment.
- Keep progress local and distinguish word, phrase and sentence skills; exact thresholds and intervals remain to be designed and tested.

## HEB-06I — Shared adaptive difficulty and manual adjustment (owner-approved v1.0 requirement, 2026-12-16)

Planned follow-up to HEB-06H. Documentation only; implementation and build require separate authorization.

- Provide a compact vertical difficulty wheel in the upper-right corner of the Assessment content, inspired by a tactile radio tuning wheel. Proposed layout pending owner approval: ribbed/knurled central drum, compact 64 dp width (approximately two-thirds of initial concept), clearly visible current band (1–6), and distinct up (+) and down (−) arrow controls with accessible labels and 48 dp touch targets. Vertical swipes snap one band at a time; tapping either arrow also changes exactly one band. Clamp to 1 and 6, visibly disable the corresponding endpoint control, avoid covering question text, and preserve automatic adaptation. No separate exercise-mode menu or settings screen is required.
- Maintain one locally persisted current difficulty for the learner, shared by Assessment and Learning. Initial placement seeds this value only; it must not remain a permanent floor or override subsequent adjustments.
- Manual changes update the shared difficulty without resetting progress, assessment evidence, review intervals or word mastery. Automatic adaptation remains enabled and continues from the adjusted level. Historical evidence must not immediately undo the manual adjustment: subsequent automatic changes require sufficient new relevant evidence. Exact stabilization thresholds remain to be calibrated.
- After each completed assessment, persist the newly evaluated difficulty (including downward adjustments) and use it when selecting subsequent words in the main Learning screen and later assessments. A manually adjusted difficulty must likewise be visible to Learning. Restore the latest persisted value across navigation, app restart and process recreation.
- Apply changes to future task selection without discarding already answered questions or duplicating evidence. Define a consistent policy for the remainder of an active session and previously saved study queues; avoid stale placement-only difficulty or silent resets.
- Difficulty guides new-word selection, not a hard eligibility barrier. Keep weak and due words from every difficulty band eligible for review. Higher/lower difficulty is not a declaration of mastery or a certified ulpan level.
- Acceptance: verify plus/minus boundary behavior; no immediate automatic reversal based solely on old evidence; upward and downward automatic changes after sufficient new evidence; shared value after assessment in Learning and after restart; retention of existing history; overdue/weak word review across bands; offline operation and no INTERNET permission. Test on Galaxy A55 in addition to unit tests.


## Block 2 — Interactive comic

**Planning decision, 2026-12-21.** Build short offline Hebrew dialogues around the grandfather and grandson story. Draw on words the learner already knows from Block 1. Keep this concept separate from external AI practice. Release timing remains open.

Use stylized static 2D panels without embedded dialogue. The app overlays speech bubbles, Hebrew text flowing right to left and interactive controls. Reuse a panel for several turns by changing the active speaker, bubble and exercise. No video production is required.

### Proposed scene sequence

1. **Listen and reconstruct.** The grandfather’s bubble starts empty. Play his line using synthesized Hebrew speech. The learner taps shuffled word tiles in the order heard. Each tap adds a word to the bubble from right to left.
2. **Read aloud.** Show the grandson’s written reply. The learner voices his part. Use offline speech recognition to compare the recognized words with the expected line. This checks the spoken text and does not establish phonetic accuracy.
3. **Respond in context.** At a dialogue turn, let the learner choose a reply that makes sense in the scene. Offer plausible alternatives that require understanding the preceding exchange. Show the other character’s reaction and continue the story.

Advance to the next panel after the assigned interaction. Vary the exercises across turns so each panel can serve the dialogue naturally.

### Proposed first prototype

Try one short scene using all three exercises across several turns. Verify that the learner can reconstruct the heard line, speak a reply and demonstrate understanding through a choice. Check that the same artwork supports multiple turns on a phone without obscuring the characters. Decide how to handle retries, unavailable voice input and acceptable wording variations before expanding production.

## Future: external AI conversation handoff (owner direction)
At completion of a suitable lesson, offer a single optional action «Скопировать для диалога». The app constructs a self-contained machine-readable text payload in memory and copies it into the system clipboard. The learner manually pastes it into an AI assistant of their choice (including voice chat where supported). The assistant, not Hebrew Learning, conducts the conversation.

- No visible JSON/file, preview screen, file picker, export history or requirement to read the payload. No generated file is necessary. A brief copy confirmation is sufficient.
- Include the lesson topic, target vocabulary/phrases/sentences, relevant meanings and grammatical context, approximate skill level and instructions to conduct a level-appropriate Hebrew dialogue, ask one question at a time and provide appropriate correction. Exact format/schema and instruction wording are deferred; JSON or structured plain text may be used.
- Generate only the learning context necessary for the conversation; exclude names, account/device identifiers, audio recordings and unrelated history. Copy only on explicit action. Do not transmit automatically, launch a specific provider, embed an API key, require an external account or add INTERNET permission. External assistant processing is outside app control; the Android system or selected assistant may display/store clipboard content. Use platform privacy features where appropriate.
- No dependency on internal dialogues: external practice can be introduced earlier, with phrases or even suitable word lessons, when lesson context is sufficiently meaningful. Core learning and assessment remain fully functional without external AI.
- No implementation, provider selection, payload schema or release commitment at this stage.

## Block 3 — Free conversation with AI via API

**Proposed sequence, 2026-12-21.** After vocabulary practice (Block 1) and guided comic dialogues (Block 2), the learner speaks in their own words. An AI model accessed through an API generates replies in the app based on what the learner actually says. Begin with familiar topics and gradually open up to unrestricted conversation. The optional clipboard handoff is independent of Block 3.

Deferred until after version 1.0. An optional in-app AI conversation mode (Gemini API is a candidate, not a final provider decision) is distinct from the already documented external clipboard handoff. Core learning must continue to work offline independently. In-app online processing, network permission, credentials/backend design, costs and privacy require a separate approved design; no changes to the version 1.0 offline contract.

- Make the conversation mode and its available/locked themes visible from the start. Explain the practical benefit (e.g. speaking with a courier, at the post office, at a shop or clinic), show a short prewritten offline example, and indicate progress toward unlocking.
- Unlock individual thematic live dialogues once the learner demonstrates mastery of the relevant vocabulary, expressions and simple sentence construction. Points or streaks may visualize progress, but repetition of already mastered easy tasks must not substitute for demonstrated knowledge. Allow advanced learners to demonstrate readiness through appropriate assessment without starting from zero.
- Keep unlocked themes available for repeat conversations; vary scenarios rather than replaying memorized scripts. Other themes remain locked until their own prerequisites are met. Eventually allow unrestricted conversation when the learner is ready.
- Adapt dialogue complexity to the learner's demonstrated skills; offer appropriate correction, and return a compact structured learning summary to help the local adaptive system identify gaps. Treat AI judgments as fallible evidence, not automatic mastery decisions.
- Maintain a provider-independent local learning profile (mastered vocabulary and grammar, recurring errors, topics and progress). Optionally retain a separate conversation-memory summary of user-approved interests and relevant prior discussions. Provide visibility, controls and deletion; minimize data sent to the selected API, avoid unnecessary personal data and do not transmit full history by default. Carry forward only relevant context at each conversation; no model fine-tuning is required.
- As language ability increases, allow naturally richer discussions on subjects the learner chooses. A sense of continuity with a familiar AI conversation partner may emerge naturally; do not design emotional dependency or artificial relationship incentives.
- Future optional rewards (e.g. correct-answer streaks and modest positive feedback) should reinforce learning, not merely engagement. Topic access is a meaningful learning milestone. Subscription pricing, free-month rewards and usage limits are deferred, as are monetization, other language apps and advanced conversation features.

Exact unlock thresholds, dialogue budgets, provider choice, memory schema and any paid service model remain undecided. This is a backlog item, not implementation authorization.

## Future: Hebrew audio import and collaborative listening practice (owner direction)

Use authentic Hebrew audio as optional learning material rather than relying exclusively on prepared lessons. This is a future feature, not authorization to implement it now.

- Import local audio files and supported voice messages through Android's file picker and share target (for example, WhatsApp, Telegram and Signal). Import only on explicit user action; no automatic access to conversations or remote upload.
- Decode supported audio formats to the recognition engine's required PCM format and transcribe locally with Zipformer2 INT8. Evaluate long recordings, segmentation, timestamps, conversational Hebrew and multiple speakers separately; do not assume the short-microphone-trial results establish long-form accuracy.
- Offer replay of short audio segments, an opportunity for the learner to understand or transcribe them independently, then reveal the machine transcript for comparison and joint correction. Allow editing uncertain or incorrect transcription without treating ASR mistakes as learner mistakes.
- Where a suitable translation module is available, offer translation of selected segments; evaluate translation quality and offline feasibility separately. Allow explicitly selected unfamiliar words and phrases to be added to a personal learning dictionary and review queue.
- Preserve offline-first operation, local privacy and user control of retained audio/transcripts; no mandatory internet, accounts or paid services. Provide deletion of imported material and derived transcripts. Optional external AI assistance must remain user-initiated and outside the app's core workflow.
- Consider an optional separately installed/downloaded Whisper Turbo model for long or difficult recordings only after device and accuracy testing. Do not include it in the base APK or require it for learning. Any future in-app downloading/network permission requires a separate design decision.
- During production voice integration, keep the ASR input contract independent of microphone capture so future file decoding can feed the same engine. The 30-second microphone safety limit and automatic pause endpoint must not be applied to imported files. Preserve streaming/chunked processing and bounded memory for low-cost devices.
- Acceptance criteria and UI are deferred. No commitment to a particular translation engine, model download mechanism, audio format list, speaker diarization, release date or stage order.

## Future: shared Android foundation for separate language apps

- Defer this follow-up until after version 1.0 acceptance; finish and review HEB-07F and subsequent voice work first. Keep Hebrew Learning as the first standalone app. Each future language gets a separate Android app and APK with its own application ID and only the assets needed for that language.
- Reuse the app infrastructure for navigation, learning cards, exercises, local progress and review scheduling, and microphone capture. Supply the target language through build configuration. Keep the vocabulary, lessons, grammar examples, accepted answers, writing direction, answer normalization, and offline speech assets and model configuration specific to each language.
- Validate the design with a separate Spanish pilot APK containing one short lesson. Acceptance: the same shared code displays the cards, runs an exercise, and saves and restores its result. Verify that the Spanish APK contains only its own course assets and that Hebrew behavior and existing vocabulary IDs are preserved.
- Validate Spanish offline speech recognition on the target device separately from the first pilot. The pilot is a planning milestone and does not commit to a full Spanish course or a release.

## HEB-10A–C — Offline dictionary pronunciation (owner direction, 2026-12-18)

Planned audio workstream after the current HEB-09 card/illustration work; documentation only, not implementation authorization. These audio task IDs are distinct from the earlier proposed HEB-10 contextual-word-combination curriculum stage, whose scope and identifier remain unchanged. Audio playback is an existing v1.0 acceptance requirement, not a new online feature.

The current HEB-09A development branch contains 680 vocabulary entries and 116 root-family presentations. Prepare pronunciation for every current vocabulary ID, including independently reachable relatives. Reconcile against the latest accepted catalog before implementation; do not expand the vocabulary or silently change the historical release boundary in this planning edit. The existing HEB-08A recording plan covers 300 words and must be updated; its approval registry is initially empty. Reuse its stable IDs and review/checksum policy.

### HEB-10A — Voice selection and feasibility (planned)

- Compare suitable Modern Hebrew TTS engines, prioritizing local/open options without per-request fees; check actual Hebrew support, availability, output quality, and redistribution rights for generated clips before choosing a provider. Do not assume any candidate is available or licensed.
- Generate 20–30 representative pilot clips, including common words, weak roots, multisyllabic words, ambiguous unpointed spellings, and different intended lexical readings. Use verified vocalized/phonetic inputs and meaning context as appropriate; retain unpointed Hebrew on learning cards.
- Compare intelligibility, naturalness, stress, pronunciation, silence, and consistency. Obtain fluent Hebrew linguistic review and owner acceptance of a voice/style from the pilot, not approval of hundreds of clips individually.
- Compare Android-compatible compressed formats (Opus in an appropriate container preferred for evaluation, MP3/AAC as alternatives), quality, size and playback compatibility on Galaxy A55. Preserve WAV masters if practical. Choose the format only after verification.
- Deliver a reproducible synthesis and review plan, selected engine/voice, pilot clips, rights evidence, estimated storage and any blockers. Do not start full production without acceptance.

### HEB-10B — Resumable mass audio production (planned; after accepted HEB-10A)

- Refresh `data/hebrew-word-audio-plan.json` from the accepted catalog (currently 680 IDs). Resolve intended pronunciation for every lexical sense using verified vocalization/stress; do not synthesize ambiguous bare spelling blindly. Coordinate with the HEB-09B linguistic review.
- Generate separate clips automatically by stable word ID in configurable batches, with deterministic filenames, checkpoints, retries, duplicate detection and resumable progress. Reuse each approved word clip in standalone and root-family cards rather than generating family-specific duplicates; distinct pronunciations require distinct validated mappings.
- Normalize volume without clipping, trim excess silence, encode using the accepted settings and validate file format, duration, decodability, completeness and SHA-256. Automated ASR/technical checks alone cannot certify pronunciation. Review every clip linguistically, prioritizing ambiguous and low-confidence items for fluent human review; never mark unreviewed clips approved. Do not require the owner to review each small batch.
- Maintain `data/hebrew-audio/approved.json` with checksums, review and rights confirmation; update `tools/validate_word_audio.py` and tests for the accepted catalog and format. Keep unapproved candidates separate. Record coverage, rejects, unresolved readings, final asset size and license evidence.
- No runtime integration, paid API dependency or vocabulary expansion in this task.

### HEB-10C — Offline playback and listening integration (planned; after accepted HEB-10B)

- Package validated local audio only and load by stable vocabulary ID. Add accessible pronunciation playback on standalone and root-family words; each family member uses its existing word clip.
- Implement lifecycle-safe playback, interruption/cancellation, appropriate audio focus, error and missing-clip handling, and offline listening exercises/audio hints only when the approved clip and assessment policy allow them.
- Preserve existing ASR recording/playback, progress, adaptive behavior, recall/reveal, two-hint limit and no mandatory keyboard input. An audio hint is assisted evidence, not unaided mastery. Distinguish recognition errors from pronunciation assessment.
- Verify complete approved coverage against the accepted catalog, playback on Galaxy A55 including airplane mode, navigation and interruption handling, regression tests, accessibility and asset size. Keep the app fully offline with no INTERNET permission, accounts, advertising, analytics or paid runtime services.
- Audio acceptance is required before claiming complete release readiness. No APK assembly, GitHub Actions or merge without separate authorization.

### Delivery and interruption policy

Each audio task uses a separate verified base and working branch, `[skip ci]` commits, local tests and explicit remote verification. If GitHub access fails, retain work locally and export a downloadable ZIP of changed files (including audio binaries where applicable), a complete Git binary patch, a machine-readable manifest with base/final revisions and tree SHAs, file operations and SHA-256 checksums, validation results and import instructions. If attachments are unavailable, provide complete transferable textual source/patch data and explicitly identify any binaries that cannot be transferred; never claim successful synchronization or complete audio coverage without evidence.

## Coordination and acceptance
- Keep HEB-07A and design work isolated; review/accept before merging. The design branch design/heb-04-adaptive-assessment contains detailed assessment rules and preliminary image eligibility, not a completed visual test.
- Design approval precedes production UI and mass illustration generation. Review linguistic content before mass audio/illustration production.
- Maintain separate task branches, review changes against requirements, run local build/tests/lint and device acceptance when applicable. No GitHub Actions or release without separate authorization.
- Future stage numbers and exact delivery order are provisional; do not start tasks solely because this roadmap lists them.
