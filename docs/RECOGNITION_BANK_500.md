# Recognition bank — 500 words

2026-12-17. Owner requested question-bank extension following vocabulary expansion. Base `2b80b218aa950bc595d4c68a7df2da5a39be6ff6`.

- Existing 300 mappings unchanged. 200 additional questions keyed by stable IDs he-301–he-500; two editorial distractors per question, three distinct answer options. Prompts are Hebrew words; correct answers are full Russian translations. No illustration, transcription or audio clue. Existing presentation shuffle is unchanged.
- Candidate export: `data/hebrew-recognition-bank-500.json`. Kotlin RecognitionBank supports both 300 and 500 catalogs; the current APK continues packaging the original 300-word catalog. RecognitionBank skips questions when their target/distractors are missing; no incomplete questions.
- Coverage by proposed lexical tier: {"1":110,"2":132,"3":91,"4":67,"5":50,"6":50}. These are internal tiers, not ulpan levels. Actual placement algorithm is unchanged, including its known incorrect upward promotion; address it as a separate task before integration.
- Static checks: 500 mappings, all IDs exist, exactly three distinct IDs per question, all translations nonempty, no duplicate normalized semicolon-separated answer parts (case/ё normalized). Original 300 mapping retained exactly.
- Added JVM regression test loading the candidate catalog as test data only, asserting complete coverage, option uniqueness, correct translations, reorder invariance, preservation of original questions, and safe handling of missing alternatives. Existing 300 tests retained. Test fixture tracked by Gradle inputs. No Android build/CI executed yet; runtime catalog and metadata remain unchanged.
- Independent native-speaker review of distractors, homographs and alternative meanings is still required. String disjointness is not proof of semantic disjointness. No spoken-answer expansion, grammar, text comprehension, new ASR assets, or APK in this task.
