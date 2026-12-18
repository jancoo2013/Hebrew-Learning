# Approved learning cards — 2026-12-18

**Status: owner-approved visual direction.** This replaces earlier experimental learning-card variants. It is a design reference, not a screenshot of implemented code.

![Approved standalone and root-family cards (reduced preview)](approved-preview.webp)

## Source and integrity

- Final approved image: two screens, apple and learning/studying verb, with cool gray surfaces, no niqqud and no example sentences. Original PNG: 1536 × 1024, 1,781,120 bytes; SHA-256 `991391bff17724012658ab695ecfeab5b22a1a5c44dd097b5c1823a278137eb9`.
- Repository preview: 384 × 256 WebP, 6,758 bytes, downscaled from that exact image without retouching. SHA-256 `67140f24893b92df8ce7b2352db011798f24528f89d632ee32fc6ed4ce7dafd7`. The full-resolution binary is not stored in this commit because the current upload path does not expose its bytes; use the original attachment to replace or supplement the preview later.
- The layout reference is authoritative for composition, color and hierarchy, not for the generated Hebrew typography, highlighted letter indices, exact aspect ratios, screen counters or displayed UI labels.

## Mandatory design

- Existing dark application theme, Jerusalem background, top bar, progress indicator and four-tab navigation remain unchanged.
- Portrait learning card, neutral light-gray surface without yellow/cream tint, rounded corners, thin neutral outline, soft restrained shadow and subtle depth. The illustration is a separate asset; category tag is a small rounded pale label.
- Illustration: clean, expressive softly volumetric 2D, natural colors, controlled details, soft shadows, visible central subject and breathing room; preserve the original approved apple art style. Landscape 4:3 is the working target from the discussion; do not distort/crop legacy art or treat the approximate mockup geometry as exact measurements.
- Standalone card: category, illustration, large Hebrew word **without niqqud**, Russian pronunciation with stress, Russian translation. No extra phrase panel (including “У меня есть яблоко”).
- Root-family card: same surface and hierarchy, one shared illustration, anchor word and translation followed by compact related-word blocks with their own unpointed Hebrew, Russian transcription and translation. For two relatives, use the side-by-side compact layout if legible; allow responsive wrapping/stacking if needed. No separate root heading or example sentence.
- Use audited root letter indices from data. Highlight only the shared root letters with a blue accent; the generated reference has imperfect highlighting. For the learning-family example, logical zero-based indices are ללמוד [1,2,4], לימוד [0,2,4], תלמיד [1,2,4]. Do not copy the highlighted pixels or use the prefix as a root letter.
- Preserve the ten approved category colors in the palette for categorization and other UI; do not use them as full saturated learning-card surfaces.
- Keep controls live and accessible, preserve recall/reveal behavior, progress, word IDs, root data, phrase data, offline operation and the dark-only UI. Do not delete language data merely because example phrases are no longer shown on these cards.
- All learning cards must have semantically appropriate local illustrations; no placeholder artwork in the release. No embedded word labels. Keep the artwork and typography separate.

## Implementation status

Visual design approved. This commit changes documentation and adds the reference preview only; it does not change Kotlin, runtime illustration assets, the category palette, learning algorithms, tests or APK. Exact color/size values beyond the visual approval are implementation choices to be verified in rendered phone screens. Existing general interface references are retained, but their older learning-card designs are superseded.

## Supplemental ten-card reference — 2026-12-18

The first five approved examples and five further examples are archived as a [ten-card visual contact sheet](ten-card-reference.svg) with [exact verified dictionary data, root-letter indices and batch QA policy](ten-card-reference.json). The SVG embeds a reduced WebP preview; full-resolution PNG sheets are retained in the project conversation attachments and identified by SHA-256 in the manifest. The preview is for visual direction, not a runtime asset or independent linguistic approval. All ten target IDs and all four root families were compared with the current 680-word source and stored root presentation. Preserve this reference and use deterministic text rendering for future batches. Track standalone and family presentations separately; no runtime changes or APK build.
