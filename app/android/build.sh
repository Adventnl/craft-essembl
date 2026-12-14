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

mode="${1:---debug}"
case "$mode" in
  --debug) manifest_flags=(--debug-mode) ;;
  --release)
    : "${FITTING_ROOM_RELEASE_KEYSTORE:?Set the path to your release keystore}"
    : "${FITTING_ROOM_RELEASE_ALIAS:?Set the release signing key alias}"
    : "${FITTING_ROOM_RELEASE_STORE_PASS:?Set the keystore password in the environment}"
    : "${FITTING_ROOM_RELEASE_KEY_PASS:?Set the signing key password in the environment}"
    manifest_flags=()
    ;;
  *) echo 'Usage: build.sh [--debug|--release]' >&2; exit 2 ;;
esac

mkdir -p "$project/build/outputs"
work="$(mktemp -d "$project/build/work.XXXXXX")"
trap 'rm -rf "$work"' EXIT
mkdir -p "$work"/{classes,dex,generated,assets/pieces}
cp "$project"/../web/pieces/*.webp "$work/assets/pieces/"
cp "$project"/src/main/assets/*.txt "$project"/../web/sample-catalog.json "$work/assets/"

"$tools/aapt2" compile --dir "$project/src/main/res" -o "$work/resources.zip"
"$tools/aapt2" link -I "$platform" "${manifest_flags[@]}" --manifest "$project/src/main/AndroidManifest.xml" \
  --java "$work/generated" -A "$work/assets" -o "$work/resources.apk" "$work/resources.zip"

python3 "$project/generate-board-rules.py" "$project/../web/board-rules.json" "$work/generated/BoardRules.java"

python3 - "$work/generated/CompanionEndpoint.java" <<'PYTHON'
import json
import os
from pathlib import Path
import re
import sys
from urllib.parse import urlsplit

origin = os.environ.get("FITTING_ROOM_ORIGIN", "http://127.0.0.1:38471").rstrip("/")
url = urlsplit(origin)
if origin != "http://127.0.0.1:38471" and (
    url.scheme != "https" or not re.fullmatch(r"[a-zA-Z0-9.-]+(?::[0-9]{1,5})?", url.netloc)
    or not url.hostname or url.path or url.query or url.fragment or origin != f"https://{url.netloc}"
    or (url.port is not None and not 1 <= url.port <= 65535)
):
    sys.exit("FITTING_ROOM_ORIGIN must be an HTTPS origin with no path, credentials, query or fragment.")
Path(sys.argv[1]).write_text(
    "package com.fittingroom.android; final class CompanionEndpoint { static final String URL = "
    + json.dumps(origin) + "; }\n",
    encoding="utf-8",
)
PYTHON

sources=()
while IFS= read -r -d '' source; do sources+=("$source"); done < <(
  find "$project/src/main/java" "$work/generated" -name '*.java' -print0
)
"${java_bin}javac" --release 11 -proc:none -classpath "$platform" -d "$work/classes" "${sources[@]}"
"${java_bin}jar" --create --file "$work/classes.jar" -C "$work/classes" .
if [[ "$mode" == --release ]]; then
  "${java_bin}java" -cp "$tools/lib/d8.jar" com.android.tools.r8.R8 --release --lib "$platform" \
    --min-api 29 --pg-conf "$project/release.pro" --pg-map-output "$work/mapping.txt" \
    --output "$work/dex" "$work/classes.jar"
else
  "$tools/d8" --release --lib "$platform" --min-api 29 --output "$work/dex" "$work/classes.jar"
fi
(cd "$work/dex" && zip -q "$work/resources.apk" classes.dex)
"$tools/zipalign" -f -p 4 "$work/resources.apk" "$work/aligned.apk"

if [[ "$mode" == --release ]]; then
  apk="$project/build/outputs/fitting-room-release.apk"
  "$tools/apksigner" sign --ks "$FITTING_ROOM_RELEASE_KEYSTORE" --ks-key-alias "$FITTING_ROOM_RELEASE_ALIAS" \
    --ks-pass env:FITTING_ROOM_RELEASE_STORE_PASS --key-pass env:FITTING_ROOM_RELEASE_KEY_PASS \
    --out "$work/signed.apk" "$work/aligned.apk"
else
  keystore="${FITTING_ROOM_DEBUG_KEYSTORE:-$HOME/.android/debug.keystore}"
  if [[ ! -f "$keystore" ]]; then
    mkdir -p "$(dirname "$keystore")"
    "${java_bin}keytool" -genkeypair -keystore "$keystore" -storepass android -keypass android \
      -alias androiddebugkey -dname 'CN=Android Debug,O=Android,C=US' -keyalg RSA -keysize 2048 -validity 10000
  fi
  apk="$project/build/outputs/fitting-room-debug.apk"
  "$tools/apksigner" sign --ks "$keystore" --ks-pass pass:android --key-pass pass:android \
    --ks-key-alias androiddebugkey --out "$work/signed.apk" "$work/aligned.apk"
fi
"$tools/apksigner" verify "$work/signed.apk"
mv "$work/signed.apk" "$apk"
if [[ "$mode" == --release ]]; then
  mv "$work/mapping.txt" "$project/build/outputs/fitting-room-release-mapping.txt"
fi
printf '%s\n' "$apk"
