# Personal lessons — Stage one
- Primary path: cross-category guided sessions; categories remain optional.
- 1–5 new words per session according to recent distinct recognition answers; default 3. Up to 10 target words; a target may have several different exercises.
- New words: introduction, forward recognition, reverse recognition (where safe options exist). Existing due words: forward recognition, reverse recognition and eligible unaided spoken recall. No new phrases or grammar.
- Historical milestones are monotonic. Current recognition strength remains governed by ReviewPolicy; mistakes affect current confirmed vocabulary and review due dates, never erase attained milestones or unlocks. ASR uncertainty never counts as incorrect.
- Story progress is chapter-relative and uses current confirmed IDs, with missing story vocabulary as a bounded gate. All five milestones remain 80/180/280/390/500.
- Audio samples, story video assets and explicit teaching of inflections are not yet supplied. No pronunciation grading; no APK authorized.
- Initial scheduling parameters are provisional and should be calibrated on device.

## Route start and regression coverage
- One live start button within the stage-one route: above the blue bowl, beside the illustration's cards. No duplicate external start. The owner-approved dark route asset is not modified. The responsive light/large-text route uses the same label and action above the active stage.
- The control remains disabled until the history is loaded. UI tests wait for an enabled control, then assert real navigation and persisted queue/cursor. Previously a test could click during the interval between preference persistence and UI readiness; the earlier log only establishes a timeout, not its definitive root cause.
- Both themes: capture original ten application screens plus actual introduction, forward choice, reverse choice and lesson summary. Tests check semantics, bounds, locked stages, persisted answer outcomes and return navigation. Screenshot dimensions and uniqueness are checked in CI; aesthetic review is separate.
- The capture flow seeds a known queue to isolate UI and persistence, while the planner and real-generated-queue resume have independent tests. No release or APK build.

## Owner-approved minor UI adjustments
- Compact stage-one button: «Обучение», same navigation and stage position.
- Progress uses the unchanged ascending home route (without the learning CTA); words below phrases below dialogue. Dictionary action preserved.
- Production is dark-only; prior theme preferences migrate to dark. No theme chooser. Existing non-production composable theme branches remain for compatibility, not user-selectable. Capture requirement: 14 dark screenshots; other learning tests unchanged.
