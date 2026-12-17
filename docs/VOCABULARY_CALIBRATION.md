# HEB — Vocabulary calibration, first editorial pass

2026-12-17. Candidate only, for owner review. Based on accepted HEB-04R9 source bf75a22695aa66664196457771f95bae6fa92285. No runtime or placement changes in this task.

## Evidence and limits

- Tel Aviv University, [Hebrew Ulpan: ALEPH (Complete Beginners)](https://international.m.tau.ac.il/sites/english.register.tau.ac.il/files/media_server/TAU%20international/Study%20Abroad/Syllabi%202021-2022/Hebrew%20Syllabus%20ALEPH.pdf), page 1: approximately 400 words, everyday topics, numbers and foundational forms. It is a specific course, not a national word list.
- Hebrew University of Jerusalem, [Syllabus for Level Aleph](https://overseas.huji.ac.il/wp-content/uploads/2019/08/Syllabus-for-Level-Aleph.pdf), page 2: approximately 1000 words by the end of Aleph, along with other language skills.
- Israel Ministry of Aliyah and Integration, [private ulpanim](https://www.gov.il/en/pages/heb_studies), official course context, not a word-by-word standard. The Ministry of Education adult learning portal returned an error when opened, so no definitive official level-specific lexicon was verified.
- Pinto (2018), [Frequency Dictionary of Spoken Hebrew, supplementary materials](https://doi.org/10.5281/zenodo.1239886), 5000 ranked entries; [TSV](https://github.com/juandpinto/frequency-dictionary/blob/master/export/frequency-dictionary.tsv), blob c223043f999596c06e1976c05b128ca0eb63e2c0. Raw exact-form matches 228/300. No claim of sense-level matches: e.g. את can be an object marker or feminine pronoun, and אני has anomalously low rank in the raw list. Many infinitives are missing because of lemmatization. Absence is not evidence of low frequency. Ranking is advisory, not a calibration score.

## Candidate classification

All 300 existing IDs reviewed individually. Keep every Hebrew spelling, Russian translation, category, illustration, audio link and existing history intact. Four **relative learning-priority tiers inside the current beginner core**, not Alef/Bet/Gimel/Dalet labels. The number of tiers is a proposed editorial choice; there is insufficient evidence to populate advanced ulpan levels or distinguish six meaningful lexical classes in this small list. Do not map these four tiers to the four displayed language levels. Do not replace the live six-band metadata until the placement/adaptation contract is updated and approved.

| Tier | Purpose | Count |
| --- | --- | ---: |
| 1 | survival and immediate high-utility basics | 110 |
| 2 | routine everyday vocabulary | 132 |
| 3 | extended everyday situations and less immediate vocabulary | 41 |
| 4 | later beginner-core functional terms, contextual senses or less transparent forms | 17 |

179/300 numerical assignments differ from the old internal band number (different constructs; not an equivalence of levels). Examples: numerals zero through ten are all tier 1; face, trousers, and common family nouns are tier 2 or earlier; clinic tier 3; use and be familiar with tier 4. דבר in its everyday sense is tier 2, not advanced. No forced quotas. Frequency, immediate communicative usefulness, common primary meaning, and editorial judgment guide the ordering. Relative tier judgments require independent Hebrew teacher/native-speaker validation and learner response statistics. No official individual-word level assignment claimed.

## Next stage, not implemented here

Separate reported self-assessment (none/Alef/Bet/Gimel/Dalet/unknown) from measured lexical coverage and internal task difficulty. Do not award Gimel from five Bet questions or claim completion of Alef from 300 words. Named self-assessment is provisional; only evidence on more demanding material may justify upward changes. Within the 300-word course report measured vocabulary coverage, with uncertainty, and keep manual difficulty and spaced review. For advanced users acknowledge the course's ceiling. Grammar, phrases and text comprehension are deferred to the second learning stage, as agreed. Expanding the 300-word vocabulary, migrating prior inflated placement results, mapping tiers to adaptive bands, updating placement questions and UI, and tests require separate implementation. No existing runtime file changed, no tests or APK started.

## Static validation

300 unique IDs, exact correspondence to original dictionary and old metadata, valid tier range 1–4, all entries retain original text, 228 exact-form corpus ranks and 72 without exact rank. Candidate data: `data/hebrew-word-calibration.json`.
