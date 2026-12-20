# IPA Store

A minimal Android app for [ipatool](https://github.com/majd/ipatool).
It signs in with your Apple ID, shows App Store recommendations, searches
apps, and downloads `.ipa` files.

The app is Kotlin and Jetpack Compose, with a Material 3 Expressive UI and
Material You (monet) colors on Android 12 and newer. The Go code of ipatool
is compiled into `libgojni.so` with `gomobile bind`. Unicorn (the CPU emulator
used by Apple's SAP signing code) is built as `libunicorn.so` with ARM64
(aarch64) support only.

## Download

Get `app-debug.apk` from the [Releases page](https://github.com/skoped/ipa-store/releases/latest).

The APK supports arm64-v8a only (a 64-bit ARM phone). Install it with:

```
adb install -r app-debug.apk
```

Or copy the APK to the phone and open it. You must allow install from
unknown sources.

**Version 0.2.0 and 0.3.0 have different signing keys.** If you have 0.2.0
installed, uninstall it one time before you install 0.3.0. After that, new
versions install over the old app and keep your data.

## Use

The app has three pages, selected from the floating bar at the bottom:

1. **Browse**: App Store charts (Top Free Apps, Top Free Games, Top Paid
   Apps, Top Grossing Games) and the search field.
2. **Apps**: Top Free, Top Paid, and Top Grossing apps from the App Store.
3. **Games**: Top Free, Top Paid, and Top Grossing games from the App Store.

The charts come from Apple's App Store RSS feeds for the country of your
signed-in Apple ID (US when you are not signed in). They work without sign in.

To download an app:

1. Tap an app icon or a search result. A details sheet opens.
2. If you are not signed in, tap **Open account settings**.
3. Tap **Download .ipa**. The file is saved in
   `Android/data/com.ipatool.gui/files/downloads/`.
   To download an app that your Apple ID does not own yet, turn on
   **Get free license** first. Paid apps cannot be acquired.
4. After the download, tap **Send to iDroid**. If [iDroid](https://github.com/tiann/iDroid)
   is installed, the app sends the `.ipa` to iDroid and iDroid opens the
   install screen. If iDroid is not installed, the Android share menu opens
   instead, so you can pick iDroid or another app.

### Settings

Tap the round button at the top right. It shows your account picture when
you are signed in. Apple does not give apps a profile picture for an Apple
ID, so the button uses the picture for your email on Gravatar when one
exists, and the first letter of the account otherwise. When an update is
ready, a small dot appears on the button.

Settings has two pages at the top:

- **Appearance**: the **Wallpaper colors** switch (Material You, Android 12
  and newer), **App updates**, and the About card.
- **Account**: sign in with your Apple ID, or see the saved account and
  sign out.

Your Apple ID is saved in the app's private storage. It stays signed in
when you close the app, and when you install an update. Uninstalling the
app removes it.

### Updates

Open **Settings > Appearance > App updates** and tap **Check for updates**.
The app reads the latest release from GitHub. When a new version exists,
tap **Download update**, then **Install update**. The Android installer
opens and updates the app over the old one. Your Apple ID and settings
stay. The first time, Android asks you to allow installs from IPA Store.

The APK is signed with a fixed key (`android/ipatool-keystore.b64`, a
public test key) so each new release installs over the old app.

## Layout

- `android/`: Gradle project.
  - `app/src/main/java/com/ipatool/gui/MainActivity.kt`: the activity,
    theme, app state, helpers, and the in-app updater.
  - `Screens.kt`: the three pages (Browse, Apps, Games), the floating
    bottom bar, the profile button, app cards, and the app details sheet.
  - `SettingsScreen.kt`: the two-page Settings screen (Appearance and
    Account).
  - `app/src/main/res/drawable/`: vector icons.
  - `app/src/main/res/xml/file_paths.xml`: FileProvider paths for
    `downloads/` (send an `.ipa`) and `updates/` (install an update APK).
  - `ipatool-keystore.b64`: the fixed signing key in base64. The build
    script decodes it to `app/ipatool.jks` (not in git).
  - The prebuilt `app/libs/ipatool.aar` and
    `app/src/main/jniLibs/arm64-v8a/libunicorn.so` are not in git.
    Run `scripts/build-android.sh` to make them.
- `mobile/`: gomobile wrapper (Go). Exports `Init`, `AccountInfo`, `Login`,
  `Logout`, `Search`, `Download`, `Recommendations`, and the `Progress`
  callback.
  - It uses a file keychain in the app's private state directory.
  - It uses a stable random MAC address if Android hides the real one.
  - It sets `TMPDIR` to a folder in the app cache, because
    `/data/local/tmp` is not writable.
  - `dns.go`: if the phone's DNS fails for a name (some networks block
    `updates.cdn-apple.com`), it asks a DNS-over-HTTPS server by IP address.
  - `Search` and `Recommendations` return an icon URL (`artworkUrl`) and
    the developer name (`artistName`) for each app.
  - `recommendations.go`: reads the Apple App Store RSS charts for the
    App Store country of the signed-in account.
  - `ipatool_test.go`, `dns_test.go`, `recommendations_test.go`: host tests.
  - `recommendations_live_test.go`: live chart test, runs with
    `IPATOOL_LIVE_CHARTS=1`.
- `patches/`: changes needed for Android.
  - `ipatool.patch`: ipatool build tag change, `ArtistName` and
    `ArtworkURL` fields on the search result, and an exported
    `CountryCode` method for the account storefront. Applied to ipatool
    commit `c06da8805a2093484781bdcf39d9995a6362b530`.
  - `ipatool-cache_runtime_android.go`: new file for ipatool. It reads the
    path of `libunicorn.so` from the `IPATOOL_UNICORN_LIBRARY` env variable.
  - `unicorn-android.patch`: Unicorn 2.1.4 changes. The JIT write-protect
    code now also builds for Android.
- `scripts/build-android.sh`: builds all parts and the APK.
- `.github/workflows/build-apk.yml`: builds the APK on each push to `main`
  and attaches it to the release `v0.5.0`.

## Build steps

Tools used: Go 1.27, JDK 17, Gradle 9.8.2, AGP 9.5.3, Kotlin 2.4.21,
Android SDK platform 37.1 with build-tools 37.0.0, NDK 27.2, CMake 3.22,
and gomobile/gobind in `~/go/bin`.

Set `ANDROID_HOME`, `ANDROID_NDK_HOME` and `JAVA_HOME`, then run from the
repo root:

```
scripts/build-android.sh
```

The script does these steps:

1. Downloads Unicorn 2.1.4, applies `patches/unicorn-android.patch`, and
   cross-compiles `libunicorn.so` for arm64-v8a with the NDK.
   It sets `-DUNICORN_ARCH=aarch64`, because the SAP code opens an ARM64
   engine. Copies it to `android/app/src/main/jniLibs/arm64-v8a/`.
2. Clones ipatool at the commit above, applies `patches/ipatool.patch`, and
   copies `patches/ipatool-cache_runtime_android.go` into place.
3. Runs `gomobile bind` in `mobile/` and writes `android/app/libs/ipatool.aar`.
4. Decodes the fixed signing key, then runs `gradle :app:assembleDebug`.
   Output: `android/app/build/outputs/apk/debug/app-debug.apk`.

Host tests of the wrapper (from `mobile/`):

```
go test ./...
IPATOOL_LIVE_CHARTS=1 go test -run TestRecommendationsLive ./...
```

## What was checked

- Host test of the wrapper (`go vet ./...`, `go test ./...`): pass. It
  covers init, empty account, "sign in first" errors, empty login input,
  the DNS fallback, and App Store feed parsing (including single-entry
  feeds).
- Live chart test (`IPATOOL_LIVE_CHARTS=1`): pass on the host. Browse
  returns 4 shelves, Apps returns 3 shelves, Games returns 3 shelves. Each
  shelf has apps with ID, name, bundle ID, and icon URL.
- `gradle :app:assembleDebug`: pass. The APK is versionCode 5 / versionName
  0.5.0, contains `lib/arm64-v8a/libgojni.so` and
  `lib/arm64-v8a/libunicorn.so`, and has the permissions `INTERNET` and
  `REQUEST_INSTALL_PACKAGES`. The AAR exports `Mobile.recommendations` and
  `AppInfo.getArtistName`.
- The APK is signed with the fixed key (certificate SHA-256
  `F0:87:71:43:51:46:ED:48:78:51:87:75:97:03:02:2D:68:B2:3A:24:AE:90:E1:45:25:7D:0E:D7:15:AB:B9:2A`),
  so later builds with the same key install over it.
- Earlier: version 0.2.0 built and its CI run passed. `libunicorn.so`
  exports `uc_open`, `uc_mem_map`, `uc_ctl`, `uc_emu_start`, and contains
  the ARM64 engine (`uc_init_aarch64`).

## What was NOT checked

- The app was NOT run on a device or emulator. The build machine has no KVM,
  so no Android emulator can start. Real sign in, search, chart display,
  app icon loading, Send to iDroid, the update installer, the floating bar
  layout, and the Settings pages are not tested on a phone.
- Unicorn was cross-compiled and its symbols were checked, but it was not
  executed on an ARM64 Android system.
- The live GitHub update check and APK download were not run on a phone.
  The same URLs were checked from the host with `curl`.

## License

MIT. See `LICENSE`. The app contains code from ipatool and Unicorn.
