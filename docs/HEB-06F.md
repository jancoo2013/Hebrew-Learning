# HEB-06F — Hebrew vocabulary difficulty

The Hebrew difficulty file has one rating per stable vocabulary ID. Each rating estimates how readily an adult Russian-speaking learner may recognize and retrieve the catalog meaning in everyday Modern Hebrew. Band numbers are internal estimates. The placement labels refer to a different, broader notion of proficiency.

## Editorial method

Each form was reviewed with its Russian gloss, pronunciation and, where available, the enriched entry's vocalization and grammar. Everyday exposure and usefulness set the initial expectation. Familiar loanwords and easily pictured meanings generally help. Unpredictable vowels in unpointed Hebrew, unfamiliar consonant sequences, gender or inflection that affects retrieval, and frequent competing readings or meanings can raise the rating. Practical exposure can outweigh those factors. Category, ID number and catalog position carry no weight. The distribution follows the contents of this everyday core.

| Band | Editorial anchor | Words |
| --- | --- | ---: |
| 1 | Immediate everyday staples or transparent loanwords, e.g. מים, תודה, קפה | 52 |
| 2 | Common concrete words and actions with a modest retrieval burden, e.g. חלון, לקנות | 104 |
| 3 | Everyday words with more form or meaning to distinguish, e.g. חשמל, כרטיס | 84 |
| 4 | Greater inflectional, spelling or semantic demands, e.g. נעליים, ארוחה | 39 |
| 5 | Less transparent or more context-dependent entries, e.g. להישאר, פנים, פעם | 17 |
| 6 | Several retrieval difficulties together, e.g. להשתמש, להכיר, חשבון, חופש | 4 |

For example, the frequent and transparent אוטובוס rates below the short but polysemous דרך. מפתח and כביסה share a category and differ in everyday exposure and ease of retrieving the intended meaning. The ratings reflect the catalog glosses. For example, חשבון can also refer to an account, a bill, arithmetic or a calculation, depending on context.

The labels use editorial judgments of exposure and lexical complexity. They have yet to be calibrated with corpus counts, independent native-speaker review or learner outcomes. Frequency varies by setting. Everyday exposure may make certain words easier for learners in Israel, and recognition with niqqud can differ from recognition of unpointed text or spoken recall. Adjacent bands should be treated as approximate.

## Planner behavior

The saved placement result supplies the initial target, not a lower bound. A placement value of zero starts at band 1. Increase the target by one band only when at least eight distinct words in the current band have two or more independently correct, spaced recognition answers (or all words if the band is smaller), and these confirmed words account for at least 80% of its words with an explicit recognition result. A single correct choice or early repeated tap is insufficient. Decrease the target when at least five distinct words in the current band have explicit recognition results (or all words if fewer exist), and at least 60% of their latest explicit results are wrong. Do not immediately promote into a band with that failure signal. Recompute from saved evidence; these thresholds are provisional and should be calibrated on device sessions. Recognition difficulty remains separate from independent recall mastery. Speech matches, technical retries, skips and views are not counted as correct or incorrect recognition answers. Weak and due words retain the existing review priority regardless of band.

Unseen words are ranked by distance from the target, preferring the easier band at equal distance. When there is room for two or more new words, one slot samples a word above the target if available. All bands are eligible, including when a category has few nearby words. Missing, invalid or incomplete metadata falls back to the previous placement preference and catalog ordering. Catalog, session and progress identifiers remain stable.
