#!/usr/bin/env python3
"""Offline release gate for reviewed Hebrew word recordings; no generation or download."""
import argparse
import hashlib
import json
import sys
import wave
from pathlib import Path

def require(condition, message):
    if not condition:
        raise ValueError(message)

def load(path):
    return json.loads(path.read_text(encoding="utf-8"))

def validate(root, complete=False):
    core = load(root / "data/hebrew-core-300.json")["entries"]
    plan = load(root / "data/hebrew-word-audio-plan.json")
    approved = load(root / "data/hebrew-audio/approved.json")
    expected_ids = {f"he-{n:03d}" for n in range(1, 301)}
    require(len(core) == 300 and {e["id"] for e in core} == expected_ids, "Invalid core IDs")
    require(plan["schema_version"] == 1 and plan["language"] == "he", "Invalid audio plan")
    require(plan["format"] == {"container": "wav", "encoding": "pcm_s16le",
        "sample_rate_hz": 24000, "channels": 1}, "Invalid audio format")
    planned = {e["id"]: e for e in plan["entries"]}
    require(len(plan["entries"]) == 300 and set(planned) == expected_ids, "Missing/duplicate plan entries")
    for e in core:
        p = planned[e["id"]]
        require(p == {"id": e["id"], "hebrew": e["he"], "pronunciation_ru": e["pronunciation_ru"],
            "meaning_ru": e["ru"], "file": e["id"] + ".wav"}, f"Plan/core mismatch: {e['id']}")
    require(approved["schema_version"] == 1 and approved["language"] == "he", "Invalid approval list")
    seen = set()
    for clip in approved["clips"]:
        word_id = clip["id"]
        require(word_id in planned and word_id not in seen, f"Unknown or duplicate clip: {word_id}")
        require(clip.get("linguistic_review_passed") is True, f"Not reviewed: {word_id}")
        require(clip.get("rights_confirmed") is True, f"Rights not confirmed: {word_id}")
        path = root / "data/hebrew-audio/clips" / planned[word_id]["file"]
        require(path.is_file() and not path.is_symlink(), f"Missing recording: {word_id}")
        require(hashlib.sha256(path.read_bytes()).hexdigest() == clip["sha256"], f"Checksum mismatch: {word_id}")
        with wave.open(str(path), "rb") as audio:
            require(audio.getnchannels() == 1 and audio.getsampwidth() == 2 and
                audio.getframerate() == 24000 and audio.getcomptype() == "NONE", f"Wrong WAV format: {word_id}")
            frames = audio.getnframes()
            require(3600 <= frames <= 192000, f"Unexpected duration: {word_id}")
            pcm = audio.readframes(frames)
            require(len(pcm) == frames * 2 and any(pcm), f"Truncated or silent recording: {word_id}")
        seen.add(word_id)
    require(not complete or seen == expected_ids, f"Release blocked: {len(seen)}/300 reviewed clips")
    return len(seen)

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parent.parent)
    parser.add_argument("--require-complete", action="store_true")
    args = parser.parse_args()
    try:
        count = validate(args.root, args.require_complete)
    except (OSError, ValueError, KeyError, TypeError, EOFError, wave.Error) as error:
        print(f"FAIL: {error}", file=sys.stderr)
        return 1
    print(f"Audio plan: 300/300; approved recordings: {count}/300")
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
