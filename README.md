# Fitting Room

Fitting Room is a native Android wardrobe and outfit studio. The app works offline, with wardrobe photos, saved outfits, and style preferences stored on the device.

## Build and install

Use JDK 17 or newer and set `ANDROID_HOME` to an SDK with Android Platform 36, Build Tools 36.0.0, and Platform Tools. Android 10 or newer can run the app.

```sh
app/android/build.sh
adb install -r app/android/build/outputs/fitting-room-debug.apk
```

The build produces a debug-signed APK. The Android source is in `app/android/src/main` and uses the existing sample garment art in `app/web/pieces`.
