# Fitting Room

Fitting Room is a native Android wardrobe and outfit studio. The Catalog contains 643 searchable clothing types with white garment templates. Add clothes or build a Studio outfit from a photo. Review ChatGPT’s matches and colors before saving.

## Build and install

Use Python 3, JDK 17 or newer, and Android SDK Platform 36, Build Tools 36.0.0, and Platform Tools. The debug APK runs on Android 10 and newer.

```sh
app/android/build.sh
adb install -r app/android/build/outputs/fitting-room-debug.apk
```

## Connect ChatGPT

On the computer, install the Codex CLI, run `codex login`, and sign in with ChatGPT. Keep the Android emulator running or connect the phone with USB debugging enabled, then run:

```sh
app/android/connect-chatgpt.sh
```

Keep the companion running while you use photo recognition, outfit checks, or outfit ideas. If multiple devices are attached, set `ANDROID_SERIAL` to the intended device first. The companion uses the host’s signed-in Codex session and forwards requests through an authenticated ADB loopback connection.

Fitting Room keeps your photos, wardrobe, outfits, style profile, and reactions on the device. It sends selected photos to ChatGPT for analysis. Outfit ideas use wardrobe item details, saved looks, favorites, and recent reactions as context. Likes and “Less like this” carry over to future requests. The catalog, wardrobe, and saved outfits can be browsed offline.

## App source

Android screens use the shared views in `Components.java`, `Navigation.java`, and `BottomSheet.java`. The macOS shell bundles `app/web`, and the egui desktop app lives in `app/src`. Serve `app/web` over HTTP for a browser preview.

Edit board limits and layout presets in [board-rules.json](app/web/board-rules.json). Android and web share the examples and taste looks in [sample-catalog.json](app/web/sample-catalog.json). Keep sample IDs and the order of taste looks stable because saved outfits and votes refer to them.
