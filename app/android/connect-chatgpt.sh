#!/usr/bin/env bash
set -euo pipefail

project="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Library/Android/sdk}}"
adb="${FITTING_ROOM_ADB:-$sdk/platform-tools/adb}"
codex="${FITTING_ROOM_CODEX:-codex}"
if ! "$codex" login status 2>&1 | grep -q 'Logged in using ChatGPT'; then
  echo 'Run codex login and sign in with ChatGPT, then retry.' >&2
  exit 1
fi

umask 077
mkdir -p "$HOME/.fitting-room"
pairing="$HOME/.fitting-room/pairing"
if [[ ! -s "$pairing" ]]; then
  python3 -c 'import secrets; print(secrets.token_hex(32))' > "$pairing"
fi
"$adb" reverse tcp:38471 tcp:38471
android_user="$("$adb" shell am get-current-user)"
[[ "$android_user" =~ ^[0-9]+$ ]] || { echo 'Could not find the active Android user.' >&2; exit 1; }
"$adb" shell -T "run-as com.fittingroom.android --user $android_user sh -c 'umask 077; mkdir -p no_backup && cat > no_backup/chatgpt-pairing'" < "$pairing"
export FITTING_ROOM_CODEX="$codex"
exec python3 "$project/companion/server.py"
