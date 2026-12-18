# HEB-09A — Unified learning cards

The implementation starts from `feat/heb-story-alef-vocabulary` at commit
`179a00b660468984e5419fcbb754097ae3a14714`, tree
`9c17cb6532425478aa1008b17ac33ffb69a5ce29`. The working branch
is `feat/heb-09a-unified-card-design`. The design source is the owner-approved
18 December 2026 reference and its ten supplemental layouts.

## Rendering and data

- `LearningCard.kt` supplies the cool neutral surface, pale category label,
  illustration frame and Hebrew/Russian typography for both modes. Both call
  the same text renderer. Related words use a compact two-column layout at
  wider widths and stack when the available width or font scale calls for it.
  Text wraps with no line cap. Existing learning screens keep vertical scrolling
  and their controls below the card.
- `RootFamilyCard.kt` reads the existing runtime presentation snapshot. It uses
  the anchor and its primary members in stored order and applies the caller's
  allowed IDs in personal lessons. Category study reveals the family when the
  learner reveals the translation. Blue spans use only the stored logical
  offsets. The renderer preserves character order and explicitly sets RTL
  Hebrew paragraphs. Plain text is retained for a word whose offsets fail the
  runtime structural check. The dictionary and phrase data remain available
  to their existing callers.
- `LearningCardIllustrations.kt` maps stable IDs to local drawable resources.
  Assign the same resource to multiple IDs only for explicitly approved shared
  artwork. The renderer fits artwork into a 4:3 frame with no crop, decodes only
  the active local image off the UI thread, and samples large images to the
  frame size. An unassigned or unreadable image yields a labelled missing-art
  state. The ten original mappings were extracted from `CardReferences.kt`
  with their dictionary presentation retained.
- `LearningScreens.kt` delegates standalone cards to the shared renderer.
  The dictionary image lookups there and in `MainActivity.kt` consume the same
  existing resource IDs. The navigation, learning controls, placement,
  assessment, adaptive policy, story readiness and speech engine retain their
  existing code paths.

## Data verification

- 680 unique standalone IDs and 116 unique family anchors. The 290 displayed
  family word records exactly match the catalog spelling, Russian pronunciation
  and translation. The family sizes are 8 with zero relatives, 46 with one,
  58 with two and 4 with three.
- All 290 stored selection lists match the family-source offsets. The selected
  letters are ordered radicals, with final Hebrew letter forms normalized
  for validation only. There are 69 partial radical selections. Sixteen root
  labels include a shin or sin dot in the family source that is absent from
  the corresponding linguistic metadata spelling. Their letter identities
  agree after the comparison strips those marks. The card itself displays no
  root heading or niqqud.
- All ten supplemental reference IDs, their exact Hebrew/Russian text, and
  the four reference family word lists and offsets match the runtime data.
- The source leaves the acute accent out of 85 Russian transcriptions. The
  renderer preserves all accents supplied by the source and leaves these
  entries as written. Source-level homograph and dialogue issues recorded in
  `hebrew-linguistic-metadata-680.json` remain editorial items. This validation
  checks repository consistency. Independent linguistic review remains open.

## Illustration coverage and HEB-09B

There are 10 existing local standalone mappings out of 680 and 2 existing
family-anchor mappings out of 116. The missing counts are 670 standalone and
114 family-anchor presentations. These counts describe mappings and do not
certify independent semantic approval of the inherited illustrations. The
existing illustration inventory and proposed sharing groups were left as
source material for the separate illustration task. HEB-09B can add approved
PNG/WebP assignments through the stable-ID map without changing card text or
layout. Device and illustration acceptance are separate from integration
readiness.

## Build and test results

- `./gradlew --offline :app:testDebugUnitTest` passed all 163 tests across 31
  suites with JDK 21, Android SDK 35, the pinned local speech bundle and cached
  Robolectric dependencies. The merged debug manifest was checked for
  `android.permission.INTERNET` and had no such permission.
- The new data tests exercise all 796 presentations, reference values, stored
  spans, weak roots, final letter forms, local artwork lookup and source
  manifests. The existing regression suite covers placement, story policy,
  progress, lesson planning, recall, navigation and speech behavior.
- Robolectric captured 17 cases using the production Compose card components:
  ten approved samples, both main design examples, a three-relative and a
  zero-relative family, and narrow/large-text word and translation cases.
  The test verifies RTL paragraph direction, text bounds, missing-art behavior,
  and reveal and primary-member filtering. The real app activity also captured
  hidden and revealed study screens and a standalone personal-lesson card.
  The category test exercised translation reveal, advancing and saved state.
- The activity captures use a 393 × 820 dp native-drawing test viewport. A
  physical Galaxy A55 was unavailable, so device rendering, system inset and
  hardware accessibility behavior remain unverified. APK assembly and signing
  were outside this work.
- `git diff --check` passed. No vocabulary, linguistic metadata, illustration
  source inventory, manifest, Gradle configuration or speech files were edited.

## Changed files

| File | Change |
| --- | --- |
| `LearningCard.kt` | Shared surface, presentation and responsive related-word layout |
| `LearningCardIllustrations.kt` | Stable vocabulary-ID mapping and sampled local image rendering |
| `RootFamilyCard.kt` | Stored family presentation, allowed member filtering and offset validation |
| `LearningScreens.kt`, `CardReferences.kt`, `MainActivity.kt` | Retire the obsolete learning surface and share the unchanged drawable assignments |
| `LearningCardDataTest.kt`, `LearningCardRenderingTest.kt` | Exhaustive source checks and production Compose rendering coverage |
| `ReferenceScreensCaptureTest.kt`, `ScreenInteractionRegressionTest.kt` | Real-app reveal and navigation coverage, and updated card-content assertions |
| `docs/HEB-09A.md` | Implementation and acceptance report |
