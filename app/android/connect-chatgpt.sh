#!/usr/bin/env bash
set -euo pipefail

project="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Library/Android/sdk}}"
adb="${FITTING_ROOM_ADB:-$sdk/platform-tools/adb}"
codex="${FITTING_ROOM_CODEX:-codex}"
"$adb" reverse tcp:38471 tcp:38471
printf '%s\n' 'On this computer, sign in with python3 app/android/companion/chatgpt.py sign-in.' \
  'To pair your phone, run python3 app/android/companion/security.py pair.'
export FITTING_ROOM_CODEX="$codex"
exec python3 "$project/companion/server.py"
