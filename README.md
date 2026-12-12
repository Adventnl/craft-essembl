# Fitting Room

Fitting Room is a native Android wardrobe and outfit studio. Set up your style, add clothes by camera, photo library, or manual entry, and build outfits from what you own. Today generates outfits offline. Ratings, favorites, saves, swaps, and recent wear affect suggestions. Review or remove learned signals in Profile.

## Build and install

Use Python 3, JDK 17 or newer, and Android SDK Platform 36, Build Tools 36.0.0, and Platform Tools. The debug APK runs on Android 10 and newer. Use the same signing key when installing over an existing build.

```sh
app/android/build.sh
adb install -r app/android/build/outputs/fitting-room-debug.apk
```

## Connect ChatGPT

On your computer, install the Codex CLI, run `codex login`, and sign in with ChatGPT. Start the Android emulator or connect your phone with USB debugging enabled, then run:

```sh
app/android/connect-chatgpt.sh
```

Keep the companion running and open Settings in Fitting Room to check the connection. If multiple devices are attached, set `ANDROID_SERIAL` to the intended device first.

In **Add clothes**, choose **Scan your clothes** or **Choose photos**, then **Identify clothes**. ChatGPT suggests garment types, colors, and visible brands. Each detection uses a crop of the selected photo. Open the detected piece to adjust the crop, correct its details, or read a close-up label photo before saving. Manual entry and crop editing work offline.

Choose **Check with ChatGPT** to send a photo for outfit feedback, or **Ask ChatGPT** to send eligible garment details and style preferences for outfit ideas.

The macOS app and browser both suggest a crop locally. In the macOS app, Apple Vision also identifies clothing, reads labels, and can remove the background inside an adjusted crop.

## App source

The native app is in `app/android`. The macOS shell bundles `app/web`, which can also be served over HTTP. The egui desktop app lives in `app/src`.

Android and web share [board rules](app/web/board-rules.json) and [sample pieces and looks](app/web/sample-catalog.json). Keep sample IDs and existing look indices stable because saved outfits and ratings refer to them.
