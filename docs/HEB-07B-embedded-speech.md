# HEB-07B — Embedded Hebrew speech recognition

The comparison app is in `diagnostics/embedded-speech`. It has its own package, launcher, Gradle build and permissions. The reusable Java interfaces and two JNI backends live in the `com.jancoo.hebrewlearning.asr` package. The comparison screen and HEB-07A fixtures call the recognizer without supplying expected answers or prompts.

## Configurations

| Engine | Weights | Model size in bytes | Runtime |
| --- | --- | ---: | --- |
| ivrit.ai Whisper Large V3 Turbo | Q8_0 from the official GGML export | 874,188,075 | whisper.cpp v1.8.3, four CPU threads |
| Same checkpoint | Q5_1 | 624,065,675 | Same runtime |
| Same checkpoint, compact comparison configuration | Q4_0 | 473,992,235 | Same runtime |
| Yakov Kolani / ivrit.ai Zipformer2 66M streaming Hebrew | Published INT8 encoder, decoder and joiner plus tokens | 72,316,960 | sherpa-onnx v1.12.20, ONNX Runtime 1.17.1, two CPU threads |

Exact repositories, commits, sizes and SHA-256 digests are in `diagnostics/embedded-speech/tools/dependencies.json`. The safetensors SHA is from the official LFS metadata. The preparation flow uses the official GGML export. Q8_0, Q5_1 and Q4_0 were produced locally with the pinned whisper.cpp quantizer and checked against the published handoff digests. Weight files are generated outside the Git tree.

The APK uses mono 16 kHz PCM in RAM. Zipformer receives frames and decodes ready chunks during capture, then flushes with 1.5 s of synthetic silence as documented for this model. Its Hebrew-fine-tuned transducer can emit Latin tokens and has no decoding language flag. The application requires meaningful Hebrew output for a valid transcript. Whisper pins `he`, disables translation, timestamps and carryover context, and uses a 512-frame encoder context for the eight-second capture limit. The CPU build uses the common ARM64 baseline. The shortened encoder context and thread counts need verification against the target-device accuracy and latency gates.

The UI stops capture on request or after eight seconds. Inference runs off the main thread, with a ten-second finalization budget. Whisper observes cancellation and the deadline inside inference. In-flight sherpa-onnx decode steps and native model construction return cooperatively at the next caller boundary. App backgrounding cancels capture and queues model release. The serialized worker frees the active model before switching. Whisper reads the embedded asset directly. Zipformer materializes and validates model files in the private code cache. The app revalidates their size and SHA-256 before loading. The mic energy floor detects sufficiently quiet input and cannot distinguish the tester's voice from noise or other speakers.

The guided harness exposes raw transcripts and records exact normalized matches to the planned answer. It logs assessment separately. Its evidence policy is uncalibrated, so every diagnostic attempt yields RETRY for learning purposes. The tested assessment API can emit CORRECT or INCORRECT after a validated reliability policy confirms a meaningful final Hebrew transcript. Misses, ambiguity, silence, technical errors, corrupt models and timeouts cannot increment learning mistakes.

## Prepare and build

Use Linux x86_64, Python 3.12 or later, a JDK with `javac`, C/C++ host tools, Android platform 35, Build Tools 35.0.0, Android NDK 28.2.13676358 and SDK CMake 3.22.1. Use the SDK Manager to install these packages and accept their terms. Use a workspace with enough space for the original GGML model, a generated quantization and temporary APK copies. Model preparation needs public network access. The APK needs no network or initial provisioning.

From the repository root, set `ANDROID_HOME` and run the following. Set `profile` to `combined` for Q8_0 + INT8, `combined-q4_0` for Q4_0 + INT8, `whisper-q8_0`, `whisper-q5_1`, `whisper-q4_0` or `zipformer`.

```bash
module="$PWD/diagnostics/embedded-speech"
work="$(mktemp -d)"
profile=zipformer
python3 "$module/tools/prepare.py" "$profile" --work "$work"
./gradlew -p "$module" -PhebModelBundle="$work/$profile" \
    assembleDebug testDebugUnitTest lintDebug
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

The Zipformer-only APK contains the published INT8 files and sherpa-onnx libraries. Its screen displays Zipformer2 without an engine selector.

For `combined-q4_0` add `-PhebCompressModels` to the diagnostic Gradle command for a deflated APK transport variant. This compression preserves the exact raw GGML and ONNX bytes. The app must inflate assets during verification and loading, so cold timings should identify the packaging variant being tested.

If Gradle repository access is blocked, build and sign with the SDK tools directly.

```bash
"$module/tools/assemble-sdk.sh" "$work/$profile" "$work/HEB-07B.apk"
# For the compact combined profile use this command instead.
HEB_COMPRESS_MODELS=1 "$module/tools/assemble-sdk.sh" \
    "$work/combined-q4_0" "$work/HEB-07B-comparison-Q4_0.apk"
```

The script generates a local debug signing key beside the APK unless `HEB_DEBUG_KEYSTORE` specifies another path. Retain that key locally if updates are needed. The APKs have the same application ID. Install only the profile you intend to test, and preserve the copied report before replacing it with another profile.

Verification commands for each APK include `apksigner verify --verbose`, `zipalign -P 16 -c 4`, `aapt2 dump permissions`, `aapt2 dump badging`, a ZIP CRC pass, extraction and SHA-256 verification of all models, and `readelf -Wl` on all packaged ARM64 ELF files. Check LOAD segment alignments at least `0x4000`.

## A55 acceptance

Use the HEB-07A test matrix and thresholds in [HEB-07A-offline-speech-feasibility.md](HEB-07A-offline-speech-feasibility.md). It contains 20 isolated words, 10 short phrases, 10 wrong-answer contrasts and five controls. The app cycles the set three times for each engine. Keep the app in airplane mode with Wi-Fi and Bluetooth disabled for three cold starts and a clean offline installation. On ordinary trials stop immediately after speaking. N01 should run to the capture limit.

Copy the report after testing each profile. It contains the model load time, sampled peak and steady PSS, all guided outcomes, raw top-1 matches and stop-to-final latency. PSS observations occur approximately every 250 ms, so brief peaks may be missed. Report manual endpoint coverage with timeout counts and retain failures in the denominator. Target at most two seconds after speech ends in ordinary warm use. Diagnose lifecycle recovery, denied permissions, missing/corrupted models and repeated microphone/inference cycles. Test on an Android 16 KiB kernel or emulator in addition to static ELF and ZIP alignment checks.

An A55 held-out test and a locked reliability policy are required before choosing a production engine or enabling grading. Compare Q8_0 and the smaller configurations against INT8 on exactly the same inputs, including background conversation. Native English-to-Hebrew translation and Android platform recognition are outside this diagnostic.

## Redistribution

See the full notices in `diagnostics/embedded-speech/src/main/assets/notices`. The app embeds those notices. Credit ivrit.ai and OpenAI for the Whisper lineage and identify the local quantization change. Credit Yakov Kolani for Zipformer2, preserve the CC BY 4.0 license and link to the ivrit.ai mirror. The published INT8 model files are used as supplied. Preserve the runtime and third-party license texts with the app. The CC BY attribution also identifies the icefall base model and ivrit.ai training source.
