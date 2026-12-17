# HEB — 500-word catalog and placement v2 integration

Owner explicitly authorized integration of the expanded dictionary, question bank and algorithm, with no APK build. Based on verified design commit 1f71237896897009eb889d9b724e5ec24fbfbc83, tree c425c1cf84e63e3ba9897f1c8bd30ecebc36d0d3.

## Implemented in source

- Package the 500-word dictionary and calibrated six-band metadata offline. Existing he-001–he-300 IDs and texts remain unchanged. RecognitionBank covers all 500 words; new IDs stay recognition-only for assessment until spoken prompts are reviewed. No network permission, ASR model, category palette, or artwork changes. New words use the existing text card fallback, without invented illustrations, audio, niqqud, or examples.
- Native Kotlin placement implements the reviewed decision prototype: none starts at band 1 without quiz; unknown gets ten questions; named self-assessment gets 5–15 exact-tier questions. Actual shown IDs and correctness are replayed before persistence; no promotion from correct answers on an easier tier. No correctness cues during placement. Saveable round IDs, seed, answers and selection survive normal state restoration. Legacy scoring/picking helpers remain only for compatibility tests, not the active placement path.
- Display only Alef–Dalet as named self-assessment; numeric difficulty remains separately adjustable 1–6. Confirmed recognition and tested coverage are based on actual local history, not manual difficulty or selected language level.
- SQLite schema v3 introduces independent placement_v2 table; v1/v2 databases are migrated without deletion. Preserve old completion and receipt history. v2 submission is transactional and idempotent. Existing cached profiles may optionally take the new check from Settings. Existing saved difficulty setting is preserved (legacy manual/automatic provenance is unavailable); new learners receive the tested starting band. Reset adaptation evidence cursor when the catalog bands change.
- Updated catalog, recognition, navigation, screenshot, persistence, and placement test sources. Added exhaustive Kotlin placement test mirroring the 652-path reference and explicit Bet regression.

## Verification status

Static check of actual candidate data: 500 unique vocabulary IDs, 500 band records, 500 Kotlin question mappings matching the exported bank including all option IDs/text; no duplicate normalized answer parts. Category counts: {"home_objects":40,"food_drink":40,"verbs_basic":60,"communication":34,"relations":45,"verbs_daily":50,"people_health":50,"city_work_services":96,"time_numbers":35,"qualities_states":50}. Reference JS was checked previously. Android compilation, Gradle tests, screenshot captures and migration execution were **not run** in this task. Source is a candidate integration; not accepted as device-tested. No CI workflow changed or started, no APK built. Existing audio validation script remains the original 300-word reviewed recording-plan gate; the added 200 words do not have recorded samples. Release readiness needs revised audio/asset plan and independent linguistic review. Main branch not merged.

## Integration hardening

- Automatic training difficulty now requires both spaced current-band evidence and an actual next-band probe (at least five distinct words, or all words if fewer; 80% latest answers correct). This applies both at initialization and after assessments; manual adjustment is unchanged. Updated corresponding regression tests, not executed.
- Four-step self-assessment scale highlights only the declared level, never fills a proficiency bar. Legacy retest can be cancelled without deleting history. Settings show the saved recommendation independently from preserved training difficulty.
- Before any future APK build, update the separate CI branch's pinned source and 300-word APK checks to the new 500-word asset names/counts. No CI branch changes in this task.
