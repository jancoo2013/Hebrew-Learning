# Hebrew Learning — Development roadmap

Updated: 2026-12-15. Planning document only; not authorization to implement future stages. Preserve accepted task identifiers and existing vocabulary IDs. Sequence below is proposed and may be refined after device testing.

## Product principles
- Fully autonomous Android learning application: no required internet, accounts, advertisements, analytics, remote servers or paid APIs. Optional external AI practice is initiated and performed by the user outside the application.
- Primary device: Samsung Galaxy A55. Russian interface, Hebrew RTL support, light/dark themes, approved ten category colors, clean illustrations, depth and restrained shadows.
- Simple navigation: Learning, Assessment, Dictionary, Settings. One adaptive assessment entry point, not a menu of exercise modes.
- Progression: individual words → word combinations → complete sentences → short interactive dialogues. Increase difficulty based on demonstrated unaided mastery and contextual comprehension, not simply lesson count. Continue reviewing weaker earlier skills.
- No mandatory Hebrew keyboard input. Voice-first answers where offline recognition is verified; non-keyboard fallback if unavailable. Distinguish speech-recognition uncertainty from learning errors.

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
| HEB-10 (proposed) | Expand curriculum from words to contextual word combinations | Future; build on local skill tracking and stable vocabulary IDs |
| HEB-11 (proposed) | Complete sentences, contextual grammar and adaptive progression | Future; after phrase exercises and content validation |
| HEB-12 (proposed) | Optional external AI conversation handoff via clipboard | Future; can precede internal dialogues once meaningful lesson context exists |
| HEB-13 (proposed) | Short offline interactive dialogues inside application | Future; evaluate scripted/branching dialogue first; no cloud dependency or embedded LLM assumed |
| HEB-14 (proposed) | Import Hebrew audio, local transcription and interactive listening practice | Future; after core voice integration; validate long-form recognition and translation separately |

## Adaptive assessment decisions
- Reuse the same learning cards, hiding answers and explanations according to the exercise.
- Choose exercise type automatically based on progress, recall, listening, context and available validated assets.
- Hint 1 plays the target Hebrew word; hint 2 reveals Hebrew spelling with niqqud and optional transcription; no third hint level. Where the prompt already contains the answer modality, adapt hint availability.
- Assisted/revealed answers are not independent mastery. Recognition uncertainty means retry, not a knowledge error.
- Only use image-only prompts when the intended concept is unambiguous without labels. Otherwise use contextual text/audio exercises. Validate illustrations before enabling them for assessment.
- Keep progress local and distinguish word, phrase and sentence skills; exact thresholds and intervals remain to be designed and tested.

## Future: external AI conversation handoff (owner direction)
At completion of a suitable lesson, offer a single optional action «Скопировать для диалога». The app constructs a self-contained machine-readable text payload in memory and copies it into the system clipboard. The learner manually pastes it into an AI assistant of their choice (including voice chat where supported). The assistant, not Hebrew Learning, conducts the conversation.

- No visible JSON/file, preview screen, file picker, export history or requirement to read the payload. No generated file is necessary. A brief copy confirmation is sufficient.
- Include the lesson topic, target vocabulary/phrases/sentences, relevant meanings and grammatical context, approximate skill level and instructions to conduct a level-appropriate Hebrew dialogue, ask one question at a time and provide appropriate correction. Exact format/schema and instruction wording are deferred; JSON or structured plain text may be used.
- Generate only the learning context necessary for the conversation; exclude names, account/device identifiers, audio recordings and unrelated history. Copy only on explicit action. Do not transmit automatically, launch a specific provider, embed an API key, require an external account or add INTERNET permission. External assistant processing is outside app control; the Android system or selected assistant may display/store clipboard content. Use platform privacy features where appropriate.
- No dependency on internal dialogues: external practice can be introduced earlier, with phrases or even suitable word lessons, when lesson context is sufficiently meaningful. Core learning and assessment remain fully functional without external AI.
- No implementation, provider selection, payload schema or release commitment at this stage.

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

- Finish and review HEB-07F before starting this follow-up. Keep Hebrew Learning as the first standalone app. Each future language gets a separate Android app and APK with its own application ID and only the assets needed for that language.
- Reuse the app infrastructure for navigation, learning cards, exercises, local progress and review scheduling, and microphone capture. Supply the target language through build configuration. Keep the vocabulary, lessons, grammar examples, accepted answers, writing direction, answer normalization, and offline speech assets and model configuration specific to each language.
- Validate the design with a separate Spanish pilot APK containing one short lesson. Acceptance: the same shared code displays the cards, runs an exercise, and saves and restores its result. Verify that the Spanish APK contains only its own course assets and that Hebrew behavior and existing vocabulary IDs are preserved.
- Validate Spanish offline speech recognition on the target device separately from the first pilot. The pilot is a planning milestone and does not commit to a full Spanish course or a release.

## Coordination and acceptance
- Keep HEB-07A and design work isolated; review/accept before merging. The design branch design/heb-04-adaptive-assessment contains detailed assessment rules and preliminary image eligibility, not a completed visual test.
- Design approval precedes production UI and mass illustration generation. Review linguistic content before mass audio/illustration production.
- Maintain separate task branches, review changes against requirements, run local build/tests/lint and device acceptance when applicable. No GitHub Actions or release without separate authorization.
- Future stage numbers and exact delivery order are provisional; do not start tasks solely because this roadmap lists them.
