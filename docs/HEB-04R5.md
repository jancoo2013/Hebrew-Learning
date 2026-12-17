# HEB-04R5 — approved dark reference implementation, first pass

Base: b79f2a2ed6d8e4e2f7348530dd41d31b225a38cc, tree 4d0d6247a3ab25c7f92e56d24e75863220569078, all 103 regression tests passed before this change.

Reference: HEB-dark-theme-refined.png, owner-approved December 17, 2026. Charcoal backgrounds, dimmed Jerusalem scenery only, luminous controls, integrated Hebrew-letter difficulty scale, staged path (words, phrases, dialogue). Reuse local vector scenery in a warm dusk variant; draw a functional route with Compose. This is a code recreation, not an exact raster copy of the approved artwork. No screenshot is used as a control surface. Words opens the existing category list; future modes are visibly locked. Existing six internal difficulty bands remain, not formal proficiency certification. The light theme remains available. Preserve navigation, actual progress, ASR, SQLite, ten category identifiers and existing illustrations. No INTERNET permission.

This first pass does not implement the proposed separate name-entry welcome flow or new audio/illustrations; existing placement is restyled by the shared dark palette and backdrop. Reference-quality scenic art and comparison on A55 remain pending. Full regression must pass before a new APK is assembled. No APK assembly in this change.

Regression coverage: retain existing end-to-end home → progress → dictionary → theme navigation, verify the route's Words control scrolls to real categories, and add coverage of Hebrew-letter bands, locked future stages, active Words stage and both themes. Test count increases from 103 to 104. Run only the regression workflow, no APK until success.
