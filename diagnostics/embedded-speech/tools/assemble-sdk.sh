#!/usr/bin/env bash
# Assemble with Android SDK tools when the Gradle repositories are unreachable.
set -euo pipefail
module="$(cd "$(dirname "$0")/.." && pwd)"
bundle="$(realpath "${1:?model bundle directory}")"
apk="$(realpath -m "${2:?output APK path}")"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:?Set ANDROID_HOME to the Android SDK directory}}"
tools="$sdk/build-tools/35.0.0"
platform="$sdk/platforms/android-35/android.jar"
package=com.jancoo.hebrewlearning.embedded
key="${HEB_DEBUG_KEYSTORE:-$(dirname "$apk")/heb-debug.keystore}"
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
mkdir -p "$out"/{classes,dex,generated} "$(dirname "$apk")"
sed -e "s/<manifest /<manifest package=\"$package\" /" \
    -e 's/<application/<application android:extractNativeLibs="false"/' \
    "$module/src/main/AndroidManifest.xml" > "$out/AndroidManifest.xml"
"$tools/aapt2" compile --dir "$module/src/main/res" -o "$out/resources.zip"
"$tools/aapt2" link -I "$platform" --min-sdk-version 26 --target-sdk-version 35 \
    --version-code 4 --version-name 0.7e --manifest "$out/AndroidManifest.xml" \
    --java "$out/generated" -o "$out/unsigned.apk" "$out/resources.zip"
mapfile -d '' sources < <(find "$module/src/main/java" "$module/../../speech/src/main/java" "$out/generated" -name '*.java' -print0)
javac --release 17 -Xlint:all -cp "$platform" -d "$out/classes" "${sources[@]}"
jar --create --file "$out/classes.jar" -C "$out/classes" .
"$tools/d8" --debug --min-api 26 --lib "$platform" --output "$out/dex" "$out/classes.jar"
python3 - "$out" "$bundle" "$module" <<'PY'
import os
import pathlib
import sys
import zipfile

out, bundle, module = map(pathlib.Path, sys.argv[1:])
with zipfile.ZipFile(out / "unsigned.apk", "a", allowZip64=False) as apk:
    apk.write(out / "dex/classes.dex", "classes.dex")
    for base, prefix in (
        (module / "src/main/assets", "assets"),
        (bundle / "assets", "assets"),
        (bundle / "jni", "lib"),
    ):
        for file in sorted(base.rglob("*")):
            if file.is_file():
                store_model = not os.environ.get("HEB_COMPRESS_MODELS") and file.suffix in (".onnx", ".bin")
                compression = zipfile.ZIP_STORED if file.suffix == ".so" or store_model else zipfile.ZIP_DEFLATED
                apk.write(file, f"{prefix}/{file.relative_to(base)}", compress_type=compression)
PY
"$tools/zipalign" -P 16 -f 4 "$out/unsigned.apk" "$out/aligned.apk"
if [[ ! -f "$key" ]]; then
    keytool -genkeypair -keystore "$key" -storepass android -alias androiddebugkey \
        -keypass android -dname 'CN=Local Android Debug' -keyalg RSA -validity 10000
fi
"$tools/apksigner" sign --ks "$key" --ks-pass pass:android --v4-signing-enabled false \
    --out "$apk" "$out/aligned.apk"
"$tools/apksigner" verify --verbose "$apk"
"$tools/zipalign" -P 16 -c 4 "$apk"
"$tools/aapt2" dump permissions "$apk"
