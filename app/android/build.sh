#!/usr/bin/env bash
set -euo pipefail

project="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [[ -z "$sdk" && -d "$HOME/Library/Android/sdk" ]]; then
  sdk="$HOME/Library/Android/sdk"
fi
tools="$sdk/build-tools/36.0.0"
platform="$sdk/platforms/android-36/android.jar"
if [[ ! -f "$platform" || ! -x "$tools/aapt2" ]]; then
  echo 'Install Android SDK Platform 36 and Build Tools 36.0.0, then set ANDROID_HOME.' >&2
  exit 1
fi

java_bin=""
if [[ -n "${JAVA_HOME:-}" ]]; then
  java_bin="$JAVA_HOME/bin/"
fi
if ! "${java_bin}javac" -version >/dev/null 2>&1; then
  echo 'Set JAVA_HOME to a JDK (17 or newer).' >&2
  exit 1
fi

mkdir -p "$project/build/outputs"
work="$(mktemp -d "$project/build/work.XXXXXX")"
trap 'rm -rf "$work"' EXIT
mkdir -p "$work"/{classes,dex,generated,assets/pieces}
cp "$project"/../web/pieces/*.webp "$work/assets/pieces/"
cp "$project"/src/main/assets/garments.txt "$project"/../web/sample-catalog.json "$work/assets/"

"$tools/aapt2" compile --dir "$project/src/main/res" -o "$work/resources.zip"
"$tools/aapt2" link -I "$platform" --debug-mode --manifest "$project/src/main/AndroidManifest.xml" \
  --java "$work/generated" -A "$work/assets" -o "$work/resources.apk" "$work/resources.zip"

python3 "$project/generate-board-rules.py" "$project/../web/board-rules.json" "$work/generated/BoardRules.java"

sources=()
while IFS= read -r -d '' source; do sources+=("$source"); done < <(
  find "$project/src/main/java" "$work/generated" -name '*.java' -print0
)
"${java_bin}javac" --release 11 -proc:none -classpath "$platform" -d "$work/classes" "${sources[@]}"
"${java_bin}jar" --create --file "$work/classes.jar" -C "$work/classes" .
"$tools/d8" --release --lib "$platform" --min-api 29 --output "$work/dex" "$work/classes.jar"
(cd "$work/dex" && zip -q "$work/resources.apk" classes.dex)
"$tools/zipalign" -f -p 4 "$work/resources.apk" "$work/aligned.apk"

keystore="${FITTING_ROOM_DEBUG_KEYSTORE:-$HOME/.android/debug.keystore}"
if [[ ! -f "$keystore" ]]; then
  mkdir -p "$(dirname "$keystore")"
  "${java_bin}keytool" -genkeypair -keystore "$keystore" -storepass android -keypass android \
    -alias androiddebugkey -dname 'CN=Android Debug,O=Android,C=US' -keyalg RSA -keysize 2048 -validity 10000
fi
apk="$project/build/outputs/fitting-room-debug.apk"
"$tools/apksigner" sign --ks "$keystore" --ks-pass pass:android --key-pass pass:android \
  --ks-key-alias androiddebugkey --out "$work/signed.apk" "$work/aligned.apk"
"$tools/apksigner" verify "$work/signed.apk"
mv "$work/signed.apk" "$apk"
printf '%s\n' "$apk"
