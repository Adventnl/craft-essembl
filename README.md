# Fitting Room

Fitting Room is a native Android wardrobe and outfit studio. Set up your style, add clothes by camera or photo library, and build outfits from what you own. Today generates outfits offline. Ratings, favorites, saves, swaps, and recent wear affect suggestions. Review or remove learned signals in Profile.

## Build and install

Use Python 3.11 or newer, JDK 17 or newer, and Android SDK Platform 36, Build Tools 36.0.0, and Platform Tools. The debug APK runs on Android 10 and newer. Use the same signing key when installing over an existing build.

```sh
app/android/build.sh
adb install -r app/android/build/outputs/fitting-room-debug.apk
```

## Connect ChatGPT

On the companion computer, activate a Python virtual environment and install the dependencies with `python3 -m pip install -r app/android/companion/requirements.txt`. Install the Codex CLI and open the Fitting Room consent prompt:

```sh
python3 app/android/companion/chatgpt.py sign-in
```

Choose your ChatGPT account in the browser and allow Fitting Room to use your plan. On Android, **Settings → Manage usage** opens ChatGPT's usage settings. Run `python3 app/android/companion/chatgpt.py sign-out` on the companion to revoke its session. Your ChatGPT credentials stay on the companion.

For USB or an emulator, start the companion with `app/android/connect-chatgpt.sh`. It listens on loopback and uses ADB reverse. Set `ANDROID_SERIAL` if more than one device is connected. Re-run the launcher if the ADB connection is lost.

For wireless access, build the APK with `FITTING_ROOM_ORIGIN=https://your-hostname:38471`, then run the companion with a certificate trusted by Android and matching that hostname:

```sh
python3 app/android/companion/server.py --bind 0.0.0.0 --cert /path/to/fullchain.pem --key /path/to/privkey.pem
```

Keep the companion running. In a separate terminal under the same OS account, create a pairing code with `python3 app/android/companion/security.py pair`. In the app, open **Settings**, enter the code, and tap **Pair phone**. The code is single-use and expires after five minutes. Once paired, the phone keeps its key across normal restarts. Reinstallation or cleared app data requires a new code.

### Manage access

Run the following on the companion host under its OS account. Store companion state outside the repository in the default owner-only `~/.fitting-room` directory, or set `FITTING_ROOM_STATE` consistently for both the service and administration commands.

```sh
python3 app/android/companion/security.py status
python3 app/android/companion/security.py revoke DEVICE_ID
python3 app/android/companion/security.py disable
python3 app/android/companion/security.py enable
```

`status` shows registered devices and admitted AI requests by route over 24 hours. Revocation and shutdown immediately block new admissions. Requests already sent to Codex can finish. Configure `FITTING_ROOM_PER_MINUTE`, `FITTING_ROOM_PER_DAY`, and `FITTING_ROOM_CONCURRENCY` before starting the service. Defaults are 12 requests per rolling minute, 150 per rolling day, and two concurrent jobs across all devices.

When upgrading from the old companion, stop the old server before starting the new one and pair again. Remove the obsolete host file `~/.fitting-room/pairing` after switching. Keep the ChatGPT session, TLS key, release keystore, and companion state on their respective hosts with owner-only access.

### Release build

Set `FITTING_ROOM_RELEASE_KEYSTORE`, `FITTING_ROOM_RELEASE_ALIAS`, `FITTING_ROOM_RELEASE_STORE_PASS`, and `FITTING_ROOM_RELEASE_KEY_PASS` outside the repository. Run `app/android/build.sh --release` to create the signed, obfuscated APK in `app/android/build/outputs`. Android requires the original signing key for an in-place update.

Run the companion security tests with `python3 -m unittest discover -s app/android/companion`.

**Add clothes** opens the camera. After a capture, choose **Take another of this piece** for a back or detail view, **Next piece** to save and reopen the camera, or **Done** to save and return to the wardrobe. ChatGPT uses the photos together to fill in the piece’s details. The first photo becomes the cover. Use **Edit details** from the wardrobe to make corrections.

Choose **Check with ChatGPT** to send a photo for outfit feedback, or **Ask ChatGPT** to send eligible garment details and style preferences for outfit ideas.

The macOS app and browser both suggest a crop locally. In the macOS app, Apple Vision also identifies clothing, reads labels, and can remove the background inside an adjusted crop.

## App source

The native app is in `app/android`. The macOS shell bundles `app/web`, which can also be served over HTTP. The egui desktop app lives in `app/src`.

Android and web share [board rules](app/web/board-rules.json) and [sample pieces and looks](app/web/sample-catalog.json). Keep sample IDs and existing look indices stable because saved outfits and ratings refer to them.
