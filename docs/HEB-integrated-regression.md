# Integrated regression gate — HEB-06I / HEB-04R

Production base a2a586e16040e97f3ab0a8223be90be0c01b70c6. This branch adds tests and test-only dependencies, not new production behavior.

## Automated execution

Run :app:testDebugUnitTest, with real packaged vocabulary/palette/difficulty data and existing PCM fixtures. No assembleDebug, APK signing, lint, release, installation or publishing. Gradle compiles source/resources required by host tests, which is not an installable APK. Robolectric simulates Android 34 with native graphics for Compose interaction tests. Actual A55 hardware and appearance remain separate.

| Area | Behavioral coverage |
| --- | --- |
| Initial placement | All six bands, 40 consecutive seeded selections per band, nonrepeating sets, exact answer mapping after option shuffle, beginner/invalid submission tests, actual Compose automatic advancement and locked feedback |
| Assessment | All 300 real words, valid curated choices, isolated recall excludes ambiguous prompts, mixed modes, no duplicates or immediate repeats, weak/due priority and new-level selection |
| Adaptive learning | 25 sequential simulated sessions, evidence codec round trip, progress discovery, thresholds and spacing, one-band manual bounds, no automatic reversal from old data, technical failures do not create mastery |
| Persistence | Real SQLite v1→v2 migration, injected failure during placement transaction and rollback, retries/idempotent receipts, actual shared preference restoration without changing history |
| Voice | Existing PCM/quiet-speech and endpoint tests, decoder lifecycle, model reuse, failed/cancelled attempts, real recorded PCM retained for playback, manual production gating and diagnostics. Fake decoder/backend: not ASR accuracy measurement |
| Design and UI | Actual Compose wheel clicks/swipe/boundaries, answer lock and feedback in both themes, hidden/revealed card content and no visible English translation, actual application navigation and persisted theme, progress from history and nested dictionary filters |
| Offline assets | Existing catalog validation, all category colors, stable IDs, audio plan validation, manifest permission source check |

## Remaining device acceptance

Test screenshots on A55 (both themes, large font, landscape), contrast and glow by eye, touch ergonomics and accessibility focus, microphone permission denial/retry and quiet/short Hebrew recordings, offline in airplane mode, real model accuracy/latency, audio output, process death and physical restart. Host tests do not prove these. Audio recordings and 290 remaining illustrations are intentionally not implemented yet. No test is a substitute for linguistic review. No APK is requested by this gate.

If any assertion fails, preserve report and diagnose; do not relax a behavioral threshold to pass. An outdated SpeechAttemptTest assertion expecting hidden assessment measurements is updated to verify the newly required visible measurements, not suppressed.

## First regression run and targeted repair

Run 49916212911: 101 executed, 98 passed, 3 failed, none skipped. The two planner failures exposed a genuine eligibility/ranking bug: unused eligible recall words were rejected when their initial preferred mode was recognition. Repair preserves first-priority task, supported modes, distinct IDs and all existing evidence; adds sparse-eligibility scenarios and strengthens real-catalog mixed-mode quota assertions. The placement UI test failed before its first question assertion; the harness now settles the level-picker transition before freezing the clock, scrolls controls into view, checks feedback remains for the first second, and verifies actual submitted IDs. The production placement screen now resets the scroll position on quiz entry and question changes. This addresses a separate possible UX issue; the exact first-run UI failure is not claimed to have been a proven production defect. No APK assembly.

## Third regression run and controlled feedback boundary

Run 49943007145: 103 tests, 102 passed, 1 failed, no skips. The XML report confirms that the real placement interaction test could not find the correct-answer feedback after advancing a manually frozen Compose clock. Both attempts with that clock failed; the exact scheduler cause remains unproven. Keep normal Compose synchronization and control only the suspend feedback delay through a test-injected gate. The production default still calls kotlinx.coroutines.delay with 2000 ms. The UI test verifies each selected answer is locked, the question remains until the gate is released, exactly 2000 ms is requested per answer, and all five real IDs/results are submitted. It does not measure wall-clock duration or bypass the real answer-selection logic. No visual changes, APK assembly or test removal. Repeat the full regression suite.
