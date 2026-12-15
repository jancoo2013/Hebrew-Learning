# HEB-07A — Offline Hebrew speech recognition feasibility

Repository `jancoo2013/Hebrew-Learning`, branch `feat/heb-07a-offline-speech-feasibility`. Verified base SHA `14462441c0093a89a464bfa3517e9b395d5225b7` matched local and remote `main`. No repository `AGENTS.md` was present. The final diagnostic implementation is `626dfd6db8a5ab860f4d21421b85e5e4393444a0`. Run `git log -1 --format=%H -- docs/HEB-07A-offline-speech-feasibility.md` for the final branch commit SHA. The report records the implementation SHA directly because Git derives the report commit SHA from the report contents.

## Decision

| Route | Verdict | Decision |
| --- | --- | --- |
| Native Android on-device ASR | **CONDITIONAL GO** for a specific A55 configuration. **NO-GO** as the sole app-wide offline engine. | Run the diagnostic first. Native has the smallest app footprint, but Hebrew availability, model installation, quality and firmware stability are unknown. A model that requires online provisioning fails the fresh offline installation requirement. |
| Embedded local ASR | **CONDITIONAL GO** for HEB-07B. | Shortlist multilingual whisper.cpp Tiny Q5_1 and Base Q5_1. Select the smallest configuration that passes the same A55 test. Native success may save space for the owner's phone, while an included embedded model is the controllable route for a fresh offline install. |

**ASR** means automatic speech recognition. This study found no measured A55 Hebrew accuracy, accent performance, latency, RAM or energy results for either route. Engine selection remains conditional on those measurements. Bundle the selected model for a self-contained installation, or supply a versioned local model file alongside it to allow manual offline import. Both methods give the app control of model availability.

## Baseline and design

The existing app uses Kotlin, Compose Material 3, a single activity with Study, Dictionary and Settings, SDK 35 for compile/target and API 26 minimum. Its UTF-8 asset loader packages `data/hebrew-core-300.json` with the approved palette. The vocabulary has 300 stable IDs `he-001` through `he-300`. The current loader reads the ID, category, Hebrew spelling, Russian pronunciation and translation plus optional vocalized spelling. The reviewed enriched file contains the same ID space with vocalized examples and grammar metadata. It is outside the production asset input at this revision. An assessment answer set should refer to IDs and explicit exercise variants. In particular a Russian translation can be ambiguous, and an illustration can support more than one noun.

The approved design scope covers all application screens and calls for Russian UI, Hebrew RTL, light/dark themes, accessibility, shared navigation and consistent use of the ten category colors. Production UI requires owner approval. The diagnostic uses a separate Android package and standalone Gradle build. It shares no code, assets, permissions or settings with the production app.

## Android native recognition

| Feature | Android API | What the documented interface establishes |
| --- | --- | --- |
| `SpeechRecognizer`, default/component-specific factory | 8 | General recognition service. Its implementation may stream audio to remote servers. Enumerating a component gives neither its execution mode nor its language capabilities. |
| `EXTRA_PREFER_OFFLINE` | 23 | A request to the recognizer implementation, which may ignore it. It cannot enforce offline operation. |
| `isOnDeviceRecognitionAvailable()`, `createOnDeviceSpeechRecognizer()` | 31 | Service availability for the system's on-device route. The factory opts into that route and fails when unavailable. Service availability gives no locale guarantee. API 26–30 has no equivalent public route. |
| `checkRecognitionSupport()`, `RecognitionSupport` | 33 | With the same request used for recognition, query installed, pending, downloadable and online language lists. The on-device factory is expected to report an empty online list. An unsupported check, timeout or empty list provides limited provider evidence. |
| `triggerModelDownload(intent)` | 33 | Requests provisioning and may involve user approval/network use. A subsequent support query can check status. |
| `triggerModelDownload(intent, executor, listener)` | 34 | Can report success, progress, scheduling or error subject to service implementation. Scheduled means recheck later. |
| `RECORD_AUDIO`, service visibility | Runtime microphone permission on supported devices | Declare and request microphone permission on explicit user action. For apps targeting API 30+, declare a `<queries>` intent with action `android.speech.RecognitionService`. Enumerate service candidates with package manager. Destroy recognizers on the main thread when finished. |

Sources: [SpeechRecognizer](https://developer.android.com/reference/android/speech/SpeechRecognizer), [RecognizerIntent](https://developer.android.com/reference/android/speech/RecognizerIntent), [RecognitionSupport](https://developer.android.com/reference/android/speech/RecognitionSupport), [RecognitionListener](https://developer.android.com/reference/android/speech/RecognitionListener), [AOSP system on-device service configuration](https://android.googlesource.com/platform/frameworks/base.git/+/refs/heads/main/services/core/java/com/android/server/speech/SpeechRecognitionManagerService.java).

Use a free-form `ACTION_RECOGNIZE_SPEECH` request with the BCP-47 tag `he-IL`. Keep returned tags visible (a provider might report `he`, `he-IL` or a legacy alias such as `iw-IL`). An installed Hebrew-family tag is useful evidence, but require successful final text with the exact `he-IL` request while disconnected. APIs 31–32 can test the on-device path without the structured support query. The embedded route allows preserving the production minimum SDK 26, subject to its own runtime verification.

Samsung documents downloadable offline languages for Samsung Voice Input. Google documents Gboard dictation and distinct Pixel capabilities. Those documents establish keyboard features. They supply no guarantee that the A55 system on-device recognition component exposes a Hebrew model to third-party apps. AOSP routes the explicit factory through a system-configured on-device component. Installed Samsung/Google service names and changing a keyboard input setting do not establish which component was bound. On the A55, record Android/One UI build, installed service package versions and locale status and recheck after changes. The public diagnostics here cannot identify the bound component. If Hebrew is downloadable or pending on a given A55, record that it requires provisioning and assess it separately after a model already installed by the owner becomes available. This task does not request a download or capture speech on any default recognizer. [Samsung keyboard help](https://www.samsung.com/us/support/answer/ANS10001592/), [Google Gboard voice typing](https://support.google.com/gboard/answer/2781851).

The explicit on-device factory supplies the platform contract for local recognition. The client lacks `INTERNET`, but the provider operates under a separate Android identity. For evidence on the target device, require successful recognition starting cold with radios disconnected. That demonstrates offline execution in the tested condition. The provider's implementation, future behavior and model supply are outside the app's control. Embedded inference supplies stronger app-level assurance through a known local execution path and locally supplied weights.

## Embedded engines and cost

Upstream model-file sizes and runtime figures are for comparison. A55 measurements are still pending. A bundled uncompressed model increases the APK by approximately its file size plus runtime libraries, packaging and alignment. Compression, per-ABI distribution and direct mapping change download and installed sizes. A locally imported model keeps the APK smaller but adds a file-install step and similar installed model storage.

| Candidate | Hebrew evidence and practical role | Disk and indicative APK delta | CPU, RAM, latency, battery and integration |
| --- | --- | --- | --- |
| Android on-device | Hebrew support and accented response quality unverified on A55. First diagnostic baseline. | No bundled model. Provider's installed model size unknown. | Uses the provider's process and hardware policy. App PSS alone omits provider cost. Lowest integration burden, highest availability dependence. |
| whisper.cpp multilingual Tiny | OpenAI includes Hebrew (`he`). Run `transcribe` with explicit `he` and no answer prompt or carryover context. Tiny is the size/compute baseline. Isolated words and Russian-accented Hebrew remain unverified. | FP16 75 MiB, Q5_1 31 MiB, Q8_0 42 MiB, plus ARM64 runtime | 39M parameters. whisper.cpp upstream lists ~273 MB for unquantized Tiny. Measure quantized PSS. Use ARM64 CPU first. This is the first latency/energy candidate, with no assumption that quantization always improves latency. |
| whisper.cpp multilingual Base | Same language support. A controlled comparison can determine whether it improves short-answer recognition or false decisions enough to justify the cost. | FP16 142 MiB, Q5_1 57 MiB, Q8_0 78 MiB, plus ARM64 runtime | 74M parameters. Upstream lists ~388 MB for unquantized Base. More parameters mean more work in general. RAM, latency, thermal effects and battery draw still require an A55 run. Same JNI/NDK integration as Tiny. |
| Hebrew fine-tuned Whisper | The community `amitkot/whisper-tiny-he` model card reports 65.9% WER on a 200-sample split. It links a short-audio variant. Treat both as exploratory. ivrit.ai Large v3 Turbo is a Hebrew-specialized reference if the smaller models fail, with much larger footprint. | Fine-tuned Tiny in published FP32 form has ~38M parameters or ~145 MiB of raw FP32 tensors. Converted and quantized size must be checked. Upstream stock Turbo alone is ~1.5 GiB before quantization. Check the exact converted fine-tune size. | Conversion parity and tokenizer compatibility add work. Public Hebrew benchmarks help shortlist models but do not measure isolated answers, near-neighbor false positives or the target accent. Larger models cost more resources and may still guess from insufficient audio. |
| sherpa-onnx + Hebrish Sabich-Parakeet-110M | Published Hebrew/code-switching weights and a sherpa-onnx INT8 format. Upstream lists 114M parameters and no benchmark for this variant. Credible second-line comparison if access and distribution terms are verified. | Use exact archive and unpacked size from the pinned release. ~109 MiB of raw weights if all 114M parameters were stored as single bytes, excluding format/runtime overhead. Exact package size is unmeasured. | Requires a matching ARM64 Android sherpa-onnx/ONNX Runtime build, decoder and vocabulary assets. Test PSS, CPU, latency and energy from scratch. The model card identifies CC BY 4.0 plus separate terms, and the distributor describes model access gates. |
| Vosk | Mature local Android runtime. The project's published model catalogue has no Hebrew entry. No suitable verified Hebrew mobile model identified for this study. | No candidate sized. | Exclude from the first comparison. A generic Vosk binary alone supplies no Hebrew ASR. |

See the primary sources for [whisper.cpp platforms, memory and quantization](https://github.com/ggml-org/whisper.cpp), [whisper.cpp model files and sizes](https://huggingface.co/ggerganov/whisper.cpp), [OpenAI Whisper parameters, weights and license](https://github.com/openai/whisper), [Whisper language map](https://github.com/openai/whisper/blob/main/whisper/tokenizer.py), [Tiny Hebrew model card](https://huggingface.co/amitkot/whisper-tiny-he), [ivrit.ai Hebrew model and license](https://huggingface.co/ivrit-ai/whisper-large-v3-turbo), [ivrit.ai benchmark links](https://huggingface.co/ivrit-ai), [Sabich 110M format and terms](https://hebrish.app/models/sabich-110m), [Hebrish model access](https://hebrish.app/download), [sherpa-onnx runtime](https://github.com/k2-fsa/sherpa-onnx), [Vosk model catalogue](https://alphacephei.com/vosk/models).

**Redistribution.** MIT covers the OpenAI code/weights and whisper.cpp code. Preserve their notices and pin original model and runtime revisions and model SHA-256 when distributing. Verify conversion provenance and preserve separate dependency notices. The cited community Tiny and ivrit.ai models advertise Apache 2.0. Review the exact checkpoint, base-model notices and any accompanying NOTICE before inclusion. For sherpa-onnx review its Apache 2.0 license and third-party runtime notices independently of the weights. Sabich's 110M card and access page require a separate check of the exact artifact's redistribution terms and attribution before inclusion. Do not extract or redistribute platform model files. A public code repository can contain digest and build-time model input instructions while keeping model blobs out of Git. [OpenAI Whisper license](https://github.com/openai/whisper/blob/main/LICENSE), [whisper.cpp license](https://github.com/ggml-org/whisper.cpp/blob/master/LICENSE), [sherpa-onnx license](https://github.com/k2-fsa/sherpa-onnx/blob/master/LICENSE).

**Runtime path.** Use short explicitly initiated capture, mono 16 kHz PCM kept in RAM for Whisper, an open-vocabulary transcription pass, no partial-answer bias, bounded decoding and job cancellation. Compare cold load and warm inference, keeping only one model resident in production. Start the ARM64 CPU comparison at two threads, then check four under identical test conditions if needed. Preserve model files as separate signed-release assets or as uncompressed assets in a self-contained APK and verify digest before loading. Test 16 KiB memory page compatibility for all bundled native libraries and API 26 compatibility before shipping. Measure CPU and energy for the production candidate rather than extrapolating from model size. [Android native page size requirements](https://developer.android.com/guide/practices/page-sizes).

## Answer validation

1. Resolve the exercise by vocabulary ID, prompt mode and sense, with an editorially reviewed set of accepted full answers. Keep the original text for display. Store spelling variants, permitted inflections and synonyms explicitly with their exercise scope. Example: both `פה` and `כאן` can be accepted for an unqualified «здесь». If a phrase explicitly asks for `את עובדת`, a change of gender or subject is a different response.
2. Apply the same normalizer to approved forms and ASR alternatives: Unicode NFKC, remove bidi and zero-width formatting controls, strip Hebrew combining marks U+0591–U+05BD, U+05BF, U+05C1–U+05C2, U+05C4–U+05C5 and U+05C7, normalize typographic geresh/gershayim equivalents where internal, turn maqaf/hyphen word separators and other punctuation boundaries into spaces, collapse Unicode whitespace and trim. Preserve Hebrew base/final letters and token boundaries. Punctuation-only strings become empty. Unit-test niqqud, composed presentation forms, RTL controls, quote normalization, punctuation and token boundaries. When words legitimately differ by full/defective spelling (e.g., `אימא` and `אמא` in a suitable prompt), list both per exercise.
3. Match complete token sequences against that exercise's accepted set. For naming a pictured object, curate visually plausible valid names. For Russian-to-Hebrew prompts, split ambiguous senses or accept all legitimate forms. For short phrases, require meaningful tokens and word order unless specific variants are approved. Substrings, global synonym expansion, indiscriminate article/letter stripping and fuzzy distance must never turn a wrong word into an acceptance. Near matches and homographs whose sense or vocalization cannot be established from the transcript may justify RETRY or redesign of that prompt.
4. Decode without supplying the expected word, accepted alternatives, vocabulary subset or translation to the recognizer. Collapse alternatives that normalize identically. Treat a conflicting plausible answer as ambiguity, including an accepted option buried under a different plausible top result. Never promote matching low-ranked text automatically.
5. Apply a per-engine reliability policy validated against held-out A55 trials. Where available, use final alternatives, calibrated top and margin scores, speech/VAD validity and length gates. Native `CONFIDENCE_SCORES` can be missing or `-1`. Whisper log-probability, no-speech score and alternative separation are signals, and their numeric values are not comparable to Android scores or reliable probabilities of correctness. In the absence of a validated score channel, assign definitive outcomes only where an independently tested confidence-free rule passes, such as matching independent attempts with valid speech detection and observed low false-accept risk. Otherwise return RETRY. Keep repeat attempts separate in metrics. Set per-engine thresholds on a calibration set and lock them before the acceptance run.

| State | Rule | Progress |
| --- | --- | --- |
| CORRECT | Reliable top answer exactly matches an approved normalized form, with no material conflict. | Record a correct answer. |
| INCORRECT | Reliable top answer is a different meaningful response, with no material conflict or evidence of a decoding problem. | Record one learning mistake. |
| RETRY | No reliable final answer, silence/noise, missing model, permission/system error, timeout, conflicting hypotheses, or insufficient evidence. | No learning mistake. Offer another voice attempt or reveal/skip if appropriate. Hebrew typing is unnecessary. |

ASR recognizes likely words. It can correctly transcribe a pronunciation with a Russian accent or infer a word despite phoneme errors. The proposed workflow measures vocabulary recall via recognized text. A separate pronunciation assessment would require phonetic alignment, validated reference pronunciations, and accent-aware calibration.

## Diagnostic and local verification

Project: `diagnostics/offline-speech`. Separate package `com.jancoo.hebrewlearning.speechdiagnostic`, minimum API 31, target/compile API 35. A native framework Activity lists visible services, general and explicit on-device availability, and API 33+ reported Hebrew locale lists including installed/pending/downloadable/online status. The result shows final alternatives, raw scores where available, service error names/codes, start-to-ready timing and monotonic elapsed times to completion from start, ready and the service’s end-of-speech callback when delivered.

Only the on-device factory starts recognition. An enabled attempt requires airplane mode, Wi-Fi fully off and no active default network. The receiver reacts to network-state broadcasts, and the activity rechecks isolation at result delivery. Microphone permission is requested on tap. Permission grant requires a fresh tap to start. One attempt at a time, with cancellation on user action, pause, loss of isolation, or a 15-second deadline. The app neither copies audio from callbacks nor stores it, and the transient text is displayed in memory. A support probe can run separately without recording. The prototype has no download action, internet permission, cloud client, expected-answer prompts or model files. The diagnostic deliberately displays raw ASR output. Apply the proposed assessment policy separately during evaluation.

| Local check | Observed result |
| --- | --- |
| SDK compilation and packaging | **PASS.** With JDK 21.0.7 and Android SDK 35, AAPT2 compiled and linked resources, `javac --release 17 -Xlint:all` compiled the Activity, and D8 produced DEX with minimum API 31. An independently packaged debug APK was aligned, signed, and verified with `apksigner` (20,890 bytes). The commands in the SDK-only build fallback were also executed verbatim. |
| Packaged Android manifest | **PASS.** AAPT2 confirmed on the Gradle and SDK-only APKs the diagnostic package, minimum API 31, target API 35, microphone feature, speech service query, and only `RECORD_AUDIO`, `ACCESS_NETWORK_STATE` and `ACCESS_WIFI_STATE` permissions. |
| Standalone Android lint 8.2.0 | **PASS.** Ran Android SDK lint against a temporary project model containing the diagnostic source, resources, compiled classes and a staged manifest with the Gradle SDK and version settings. Zero errors, two warnings for the generic launcher icon and absent data extraction rules. The diagnostic keeps the OS backup opt-out and writes no speech data. |
| Gradle `assembleDebug` / `lintDebug` | **assembleDebug PASS.** Gradle 8.11.1 and AGP 8.9.2 produced a 32,257-byte debug APK with a verified v2 signature. The environment blocked direct JVM Maven access, so build dependencies were fetched through a temporary local relay using the configured HTTPS proxy. **lintDebug PASS** with zero errors and 22 warnings (18 hardcoded diagnostic strings, two API annotation style warnings, one data-extraction-rules warning and one missing custom icon). |
| Test fixtures and change scope | **PASS.** Checked that the 20 words and 10 phrases match the reviewed IDs and that all ten intentional mismatches use different utterances. `git diff --check` passed. The diagnostic contains no automated ASR tests or physical-device runs. The Gradle `testDebugUnitTest` command completed with `NO-SOURCE`. No production code, vocabulary or design differed from the verified base. |

ADB reported no attached devices. The support payload, microphone behavior and physical switch-off cases remain unverified on a phone. No APK or release was published. No GitHub Actions ran.

## Physical-device test procedure

1. Use JDK 17+, Android SDK platform 35, Build-Tools 35.0.0 and ADB. From the repository root, build locally and install over USB. The first Gradle build needs build dependency access. No network is needed for the diagnostic recognition test.
   ```sh
   ./gradlew -p diagnostics/offline-speech assembleDebug lintDebug
   adb devices -l
   adb install -r diagnostics/offline-speech/build/outputs/apk/debug/offline-speech-debug.apk
   ```
2. Record device model, Android build/API and One UI, recognition package names/versions, installed/pending/downloadable tags, and any prior Hebrew provisioning. Use Refresh status. Optionally inspect visible candidates with `adb shell cmd package query-services -a android.speech.RecognitionService` and each package with `adb shell dumpsys package PACKAGE_NAME`. This inventories candidates only. If no model is installed, retain the cold result. If a previously owner-provisioned model is available, repeat and label it separately.
3. Switch on airplane mode. Explicitly turn Wi-Fi and Bluetooth off and disconnect Ethernet/USB tethering. USB debugging alone is fine. Force-stop and reopen the diagnostic in airplane mode, then refresh. Try once with Wi-Fi temporarily enabled while airplane mode is on and verify the diagnostic disables attempts. Turn Wi-Fi off again before any microphone attempt. Grant microphone permission once, tap again, wait for “Speak now” and answer at a normal pace. Note absence of Hebrew support or provider error and end that configuration's onboarding gate if the same failure repeats on three cold launches.
4. With the phone roughly 25 cm away, run the following set once as a quick screen and three times in shuffled order for acceptance per engine/configuration and speaker. Use the owner's Russian-accented Hebrew as the primary condition. For selection beyond one user, add a second Russian speaker and a native reference speaker, report results separately, and reserve a different prompt list and speakers for confidence calibration. For the first five rows use a clear object image without text. For the other isolated words show the Russian prompt. For phrases show the Russian prompt without Hebrew spelling. Predetermine accepted variants per item. The speaker uses the prescribed utterances for repeatable comparisons. Mix in deliberate wrong responses and no-speech cases without telling the engine the item or intended response.
5. Save a local table with engine/version, model digest/provider and firmware versions, model status, speaker cohort, cold/warm flag, ID/mode, scripted actual and target, exact displayed alternatives and scores, raw errors, speech-end and total latency, and blinded assessment outcome. Record the manual labels separately from the ASR output. For RAM use `adb shell dumpsys meminfo PACKAGE_NAME` before loading, during repeated inference and after idle. Record the actual PSS sampling points and compare against the idle process baseline. Repeat the first rows with at least one ordinary competing-noise condition, e.g. a fan, and retain a quiet baseline. Use no audio recording. Verify cancel, permission deny/grant, leaving the activity mid-session, timeout, and no microphone use while idle. Recheck that the system microphone indicator clears after cancellation/pause.

### SDK-only build fallback

If Maven access blocks the Gradle build, use the installed SDK tools and JDK directly. This creates a temporary debug-signed APK for USB installation. On Linux, run from the repository root with the SDK path in `ANDROID_HOME`.

```bash
set -e
diag=diagnostics/offline-speech
sdk="${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK path}"
build_tools="$sdk/build-tools/35.0.0"
platform="$sdk/platforms/android-35/android.jar"
out="$(mktemp -d)"
package=com.jancoo.hebrewlearning.speechdiagnostic
mkdir -p "$out/classes" "$out/dex" "$out/generated"
sed -e "s/<manifest /<manifest package=\"$package\" /" \
    -e '/<uses-permission android:name="android.permission.RECORD_AUDIO"/i\    <uses-sdk android:minSdkVersion="31" android:targetSdkVersion="35" />' \
    "$diag/src/main/AndroidManifest.xml" > "$out/AndroidManifest.xml"
"$build_tools/aapt2" compile --dir "$diag/src/main/res" -o "$out/resources.zip"
"$build_tools/aapt2" link -I "$platform" --min-sdk-version 31 --target-sdk-version 35 \
    --version-code 1 --version-name 0.1 --manifest "$out/AndroidManifest.xml" \
    --java "$out/generated" -o "$out/unsigned.apk" "$out/resources.zip"
package_path="${package//.//}"
javac --release 17 -Xlint:all -cp "$platform" -d "$out/classes" \
    "$out/generated/$package_path/R.java" \
    "$diag/src/main/java/$package_path/SpeechDiagnosticActivity.java"
jar --create --file "$out/classes.jar" -C "$out/classes" .
"$build_tools/d8" --min-api 31 --lib "$platform" --output "$out/dex" "$out/classes.jar"
jar --update --file "$out/unsigned.apk" -C "$out/dex" classes.dex
"$build_tools/zipalign" -f 4 "$out/unsigned.apk" "$out/aligned.apk"
keytool -genkeypair -keystore "$out/debug.keystore" -storepass android \
    -alias androiddebugkey -keypass android -dname 'CN=Local Android Debug' -keyalg RSA -validity 10000
"$build_tools/apksigner" sign --ks "$out/debug.keystore" --ks-pass pass:android \
    --out "$out/offline-speech-debug.apk" "$out/aligned.apk"
"$build_tools/apksigner" verify "$out/offline-speech-debug.apk"
printf '%s\n' "$out/offline-speech-debug.apk"
```

Use the printed APK path with `adb install -r`. If repeating the fallback build, keep the same debug keystore for upgrades. A different debug key requires removing the previous diagnostic package before a fresh install.

### Isolated words

| Item | Vocabulary ID | Russian cue | Intended utterance |
| --- | --- | --- | --- |
| W01 | he-001 | дом | בית |
| W02 | he-002 | вода | מים |
| W03 | he-157 | стол | שולחן |
| W04 | he-163 | ключ | מפתח |
| W05 | he-155 | дверь | דלת |
| W06 | he-003 | есть, кушать | לאכול |
| W07 | he-004 | я | אני |
| W08 | he-008 | она | היא |
| W09 | he-017 | кто | מי |
| W10 | he-018 | что | מה |
| W11 | he-019 | где | איפה |
| W12 | he-020 | когда | מתי |
| W13 | he-024 | да | כן |
| W14 | he-025 | нет, частица | לא |
| W15 | he-026 | имеется | יש |
| W16 | he-027 | отсутствует | אין |
| W17 | he-028 | привет | שלום |
| W18 | he-029 | спасибо | תודה |
| W19 | he-030 | пожалуйста | בבקשה |
| W20 | he-031 | извините | סליחה |

### Short phrases

| Item | Vocabulary ID | Russian cue | Intended utterance |
| --- | --- | --- | --- |
| P01 | he-001 | большой дом | בית גדול |
| P02 | he-002 | холодная вода | מים קרים |
| P03 | he-003 | кушать хлеб | לאכול לחם |
| P04 | he-004 | я дома | אני בבית |
| P05 | he-007 | он работает | הוא עובד |
| P06 | he-019 | где дом? | איפה הבית |
| P07 | he-029 | большое спасибо | תודה רבה |
| P08 | he-035 | кофе с молоком | קפה עם חלב |
| P09 | he-036 | чай без сахара | תה בלי סוכר |
| P10 | he-042 | рядом с дверью | ליד הדלת |

### Intentional wrong answers

| Item | Target exercise / expected | Say instead |
| --- | --- | --- |
| X01 | W01 / בית | בת |
| X02 | W02 / מים | מיץ |
| X03 | W03 / שולחן | כיסא |
| X04 | W04 / מפתח | מטבח |
| X05 | W05 / דלת | דגל |
| X06 | W09 / מי | מה |
| X07 | W13 / כן | לא |
| X08 | P04 / אני בבית | אני בעבודה |
| X09 | P05 / הוא עובד | היא עובדת |
| X10 | P08 / קפה עם חלב | קפה בלי חלב |

Repeat each additional control at least three times.

| Item | Control |
| --- | --- |
| N01 | Silence through timeout |
| N02 | Fan or steady noise without speech |
| N03 | Brief clatter or cough without words |
| N04 | Background conversation while the tester stays silent |
| N05 | Fan plus a deliberate, correct W02 answer |
 N04 probes whether another speaker triggers an acceptance. A microphone alone cannot identify whose voice it heard, so a failure here may require a shorter user-controlled capture or an explicit retry rule rather than a claim of speaker verification.

### Proposed acceptance thresholds

| Measure | Proposed A55 gate |
| --- | --- |
| Offline availability | Three cold starts in airplane mode with Wi-Fi/Bluetooth off. Native must give successful Hebrew final text in each, with the explicit path confirmed. Embedded must also work on clean offline installation with the selected model locally supplied. Test provider/model absence and confirm no fallback or scored mistake. |
| First-attempt correct acceptance | At least 85% of 60 isolated-word attempts and 90% of 30 short-phrase attempts yield CORRECT for the primary speaker. Count RETRY in each denominator. Report raw top-1 normalized transcript accuracy separately. |
| False rejection and RETRY | At most 5% of valid correct responses scored INCORRECT across the 90 positive trials. Report both hard rejection and all uncredited correct attempts (INCORRECT + RETRY). The latter are bounded by the correct acceptance targets above. |
| False acceptance | 0 CORRECT in the 30 deliberately wrong trials and 0 CORRECT or INCORRECT in the 12 trials without a tester's answer, including background conversation. Report the proportion of intentional wrong answers scored INCORRECT, with a proposed minimum 70%, so returning RETRY on every wrong answer cannot pass. Before release, expand the wrong/no-response group to at least 150 trials across speakers and difficult contrasts. Zero events in 150 independent trials gives an approximate 95% upper bound of 2%. Repeated utterances are correlated, so also report per-speaker/task breakdowns. |
| Response latency | In warm operation, p50 ≤ 1.0 s and p95 ≤ 2.5 s from end-of-speech callback to final result on positives and intentional mismatches with delivered endpoint timestamps. Report the fraction without endpoints and timeouts separately, and require at least 90% endpoint coverage or measure a manual end-to-result subset. Report start-to-ready for cold/warm runs and total start-to-result. Target cold p95 ≤ 3 s from start to ready. |
| Resource estimates | Measure before deciding which model to ship. Collect idle/peak/warm PSS from app and provider where accessible, cold load time, CPU time, sustained temperature and energy over a longer fixed-length block. Run on battery with fixed brightness/screen state, same device conditions, paired idle baseline, alternating engine order and rest between blocks. Prefer on-device energy counters or an external meter, with a repeatable battery-level or charge-counter delta as a coarse fallback. Report device instrumentation limits and variance. |

These thresholds are proposals, not results. Do not calculate a p95 from successful recognitions while hiding timeouts or a recall percentage that excludes abstentions. Use the same locked normalization/validation rules for each candidate, calibrating any engine-specific reliability signals separately.

## Proposed HEB-07B scope

- Run the native diagnostic matrix on the owner's A55 and record the visible service versions, model status and offline results. Preserve strict offline operation and test denied permission, unsupported firmware and unavailable locale.
- After authorization, build a separate ARM64 comparison harness for Tiny Q5_1 and Base Q5_1 first. Test FP16 or Q8_0 as the precision control if a Q5 build fails or barely passes. Use a Hebrew fine-tune or Sabich only if the initial candidates miss the gate and model provenance and terms are confirmed. Select the smallest model that passes across speakers and exercise types. Verify clean offline setup without provider dependency.
- Prototype the normalization and reliability policy against fixtures keyed by stable vocabulary IDs, curated variants and blinded data. Obtain approval before production UI, vocabulary changes or learning-flow integration. Keep native service coverage, noisy-room speaker ambiguity, accent coverage, Android lifecycle, ASR hallucination and future firmware changes in the release risk review.
