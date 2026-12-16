# HEB-06G — Initial placement evidence

Base: b7a0c88a5be913c30d6d616195af411a3303c5ac (HEB-06E).

- Five actual multiple-choice answers become five RECOGNITION / TEXT_CHOICE evidence records with the same stable word IDs and normal review scheduling. They are not spoken-recall or pronunciation grades.
- No-Hebrew selection creates no word evidence. An incomplete or abandoned quiz creates no evidence.
- SQLite schema 2 adds a single placement completion record. Existing evidence table and records remain unchanged. Completion and all five evidence rows share one transaction. Retrying a completed transaction returns its original result without creating duplicates.
- UI preferences still provide the selected level, score, and band; SQLite completion allows recovery when a transaction was committed before preferences were saved.
- Older installations with only an aggregate result retain that result; no historical per-word answers are fabricated and no forced retest occurs.
- No changes to difficulty classification, selection planners, ASR, vocabulary, assets or network permissions.
- Integration is isolated from the concurrently developed HEB-06F branch. Merge changes in shared UI files by function rather than overwriting whole files.
- Unit tests added for mapping results, beginner and invalid submissions. Database upgrade, process restoration and device behavior require verification in the combined build. No build/CI launched.
