# HEB-06A — Adaptive learning foundation

Base: HEB-05C accepted tree 0dc97e376949ed956e71e4e3bca754ddc016fff9.

This stage introduces the local evidence and review policy only. No UI integration yet; no claim that adaptive learning is operational on the phone. The existing HEB-05C and speech engine are unchanged.

- Skill history is keyed by stable word ID; recognition, independent recall, contextual use and pronunciation are separate.
- A transcript match is only provisional recall evidence; the installed ASR does not expose validated pronunciation/mastery scores.
- Technical retries are recorded separately and never alter mastery or review dates.
- A hint or revealed answer cannot count as independent success.
- Provisional independent-success intervals: 10 minutes, 1, 3, 7, 14, 30 days. Errors and hints return to 10 minutes. Review priority: due first, weaker streak first, limited new items, then interleaved known items.
- Local persistence uses a versioned history without audio or transcripts. Storage failures must be surfaced by the UI, not ignored. No new dependency or permission.
- Placement is a prior, not an assigned mastery grade. Full per-word difficulty calibration is still pending.
- Next: integrate the unified assessment and learning UI, add verified choice prompts and conservative speech/self-report fallback, persist results once per finalized question, handle storage errors, and run Android regression checks. Audio/listening and image-only tasks remain gated on approved assets. No new release features.
