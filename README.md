<p align="center">
  <img src="ipatool-android.svg" alt="IPA Store logo" width="150">
</p>

<h1 align="center">IPA Store</h1>

<p align="center">
  The App Store, on Android.<br>
  Sign in with your Apple ID, browse the charts, search for apps, and download <code>.ipa</code> files.
</p>

<p align="center">
  <a href="https://github.com/skoped/ipa-store/releases/latest"><img src="https://img.shields.io/github/v/release/skoped/ipa-store?label=release" alt="Latest release"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="License: MIT"></a>
  <img src="https://img.shields.io/badge/Android-arm64--v8a-3ddc84.svg" alt="Android arm64-v8a">
</p>

---

A native Android front end for [ipatool](https://github.com/majd/ipatool).
It opens on the Apple App Store: sign in with your Apple ID, see charts, search and download `.ipa` files.
A Settings toggle adds a second catalogue of open source apps whose developers publish `.ipa` files.
When [iDroid](https://github.com/tiann/iDroid) is installed, the app can hand a finished download to iDroid in one tap.

The app is Kotlin and Jetpack Compose, with a Material 3 Expressive UI and Material You (monet) colors on Android 12 and newer.
The Go code of ipatool is compiled into `libgojni.so` with `gomobile bind`.
Unicorn, the CPU emulator that Apple's SAP signing code runs inside, is built as `libunicorn.so` for ARM64 (aarch64) only.

## Download

Get `app-debug.apk` from the [Releases page](https://github.com/skoped/ipa-store/releases/latest).

The APK supports `arm64-v8a` only (a 64-bit ARM phone).

```
adb install -r app-debug.apk
```

Or copy the APK to the phone and open it. You must allow installs from unknown sources.

**Version 0.2.0 has a different signing key.** Uninstall 0.2.0 one time before you install a newer version.
Every release from 0.3.0 onward uses the same key, so new versions install over the old app and keep your data.

## Features

- **Apple App Store as the main catalogue**, with charts, search, licenses, downloads and the library.
- **Optional open source catalogue** with verified developer-published builds, a cache, release version and date, size, progress and cancel. It is behind a Settings toggle that is off by default, and it has no genre filters.
- **Four pages** in the floating bottom bar: Apps, Games, Library and, when the toggle is on, Open source.
- **App Store charts** (Top Free, Top Paid, Top Grossing) for the country of your Apple ID or a country you pick, mixed with picks for you, plus pull to refresh and search.
- **Full app page** with the icon, developer, price, rating, size, description, App Store screenshots, "What's New" and a copyable App Store link.
- **Fast downloads** with raced DNS, 8-second connects, four parallel range connections for large files, a license retry and one-step license plus download.
- **Clear download steps** (Contacting Apple, Checking license, Downloading), real error text, a copy button, and Cancel that stops every connection.
- **Send to iDroid** from the app page, from the library, or for a download that just finished.
- **Library page**: search, pin, re-download, multi-select to send, delete or export the list, and an "update available" badge when the App Store has a newer version.
- **Choose where `.ipa` files are saved** with Android's system folder picker, or keep the default app folder.
- **Theme**: System, Light or Dark, plus a **Wallpaper colors** switch for Material You.
- **Saved Apple IDs**: keep more than one account and switch between them.
- **Auto-update for your library**, off by default, with a Wi-Fi only switch and a Check now button.
- **In-app updates**: IPA Store checks GitHub for a new release and installs it over the old one.
- **Small extras**: search history, pinned apps, launcher shortcuts, a wide-screen layout for tablets and landscape, and screen reader labels.

## Use

### Sign in

Tap the round button at the top right to open Settings, then the **Account** tab.
Sign in with your Apple ID. Two-factor authentication is supported.
Your Apple ID is saved in the app's private storage. It stays signed in when you close the app and when you install an update. Uninstalling the app removes it.

Apple does not give apps a profile picture for an Apple ID, so the button uses the Gravatar picture for your email when one exists, and the first letter of the account otherwise.
When an update is ready, a small dot appears on the button.

### Download an app

1. Tap an app in a chart, a search result or the library.
2. The app page opens. Tap **Download .ipa**.
   For a free app that your Apple ID does not own yet, turn on **Get free license** first. Paid apps cannot be acquired.
3. When the download finishes, tap **Send to iDroid**. If iDroid is installed, the app sends the `.ipa` to iDroid and iDroid opens its install screen. If iDroid is not installed, the Android share menu opens instead, so you can pick iDroid or another app.

By default, files go to `Android/data/com.ipatool.gui/files/downloads/`. You can pick another folder in Settings.
Downloads queue up, so you can start several apps in a row and let them run.

### Settings

Settings has three tabs at the top.

- **General**: **Open source catalogue** on or off (off by default, with the number of apps it adds), save folder, Wi-Fi only downloads, auto-send to iDroid, chart country, a connection check for three Apple hosts, and app updates.
- **Appearance**: theme (System, Light or Dark) and **Wallpaper colors**.
- **Account**: your saved Apple IDs with a quick switch, sign in and sign out, and **Auto-update library apps**.

When the open source catalogue is off, only App Store apps show in Apps, Games, Browse and search.
When it is on, open source entries show in their own section of the search results, with an "Open source" tag.
The open source catalogue lists only apps whose own developers publish an `.ipa` file.
No decrypted App Store copies are used.

The charts come from Apple's App Store RSS feeds. They work without sign in.

### Updates

Open **Settings > General** and tap **Check for updates**.
The app reads the latest release from GitHub. When a new version exists, tap **Download update**, then **Install update**.
The Android installer opens and updates the app over the old one. Your Apple ID and settings stay.
The first time, Android asks you to allow installs from IPA Store.

The APK is signed with a fixed key (`android/ipatool-keystore.b64`, a public test key) so each new release installs over the old app.

## Project layout

- `android/`: Gradle project.
  - `app/src/main/java/com/ipatool/gui/MainActivity.kt`: the activity, theme, app state, download queue, auto-update, helpers and the in-app updater.
  - `Screens.kt`: the App Store pages, the floating bottom bar and side bar, the profile button, app cards, shelves and error cards.
  - `OpenSourcePage.kt`: the open source shelf and GitHub release download.
  - `AppPage.kt`: the full app page.
  - `LibraryPage.kt`: the library page.
  - `SettingsScreen.kt`: the three-tab Settings screen (General, Appearance and Account).
  - `AppStore.kt`: app and shelf data models.
  - `Storage.kt`: saved folders, library records, export text and notification helpers.
  - `app/src/main/res/drawable/`: vector icons and the in-app logo.
  - `app/src/main/res/mipmap-*/`: launcher icon layers (foreground, round, legacy square and monochrome) for each density.
  - `app/src/main/res/mipmap-anydpi-v26/`: the adaptive icon XML, with the `<monochrome>` layer for themed icons.
  - `app/src/main/res/xml/file_paths.xml`: FileProvider paths for `downloads/` (send an `.ipa`) and `updates/` (install an update APK).
  - `ipatool-keystore.b64`: the fixed signing key in base64. The build script decodes it to `app/ipatool.jks` (not in git).
  - The prebuilt `app/libs/ipatool.aar` and `app/src/main/jniLibs/arm64-v8a/libunicorn.so` are not in git. Run `scripts/build-android.sh` to make them.
- `mobile/`: gomobile wrapper (Go). Exports `Init`, `AccountInfo`, `Login`, `Logout`, `Search`, `Download`, `Recommendations`, `CheckAppleHosts` and the `Progress` callback.
  - It uses a file keychain in the app's private state directory.
  - It uses a stable random MAC address if Android hides the real one.
  - It sets `TMPDIR` to a folder in the app cache, because `/data/local/tmp` is not writable.
  - `dns.go`: races the phone resolver and DNS-over-HTTPS, caches answers for 60 seconds, and dials all returned addresses in parallel.
  - `recommendations.go`: reads the Apple App Store RSS charts for the App Store country of the signed-in account.
  - `ipatool_test.go`, `dns_test.go`, `recommendations_test.go`: host tests.
  - `recommendations_live_test.go`: live chart test, runs with `IPATOOL_LIVE_CHARTS=1`.
- `patches/`: changes needed for Android.
  - `ipatool.patch`: ipatool build tag change, `ArtistName` and `ArtworkURL` fields on the search result, and an exported `CountryCode` method for the account storefront. Applied to ipatool commit `c06da8805a2093484781bdcf39d9995a6362b530`.
  - `ipatool-cache_runtime_android.go`: new file for ipatool. It reads the path of `libunicorn.so` from the `IPATOOL_UNICORN_LIBRARY` env variable.
  - `unicorn-android.patch`: Unicorn 2.1.4 changes. The JIT write-protect code now also builds for Android.
- `scripts/build-android.sh`: builds all parts and the APK.
- `.github/workflows/build-apk.yml`: builds the APK on each push to `main` and attaches it to the release.

## Build steps

Tools used: Go 1.27, JDK 17, Gradle 9.8.2, AGP 9.5.3, Kotlin 2.4.21,
Android SDK platform 37.1 with build-tools 37.0.0, NDK 27.2, CMake 3.22,
and gomobile/gobind in `~/go/bin`.

Set `ANDROID_HOME`, `ANDROID_NDK_HOME` and `JAVA_HOME`, then run from the repo root:

```
scripts/build-android.sh
```

The script does these steps:

1. Downloads Unicorn 2.1.4, applies `patches/unicorn-android.patch`, and cross-compiles `libunicorn.so` for arm64-v8a with the NDK.
   It sets `-DUNICORN_ARCH=aarch64`, because the SAP code opens an ARM64 engine. It copies the result to `android/app/src/main/jniLibs/arm64-v8a/`.
2. Clones ipatool at the commit above, applies `patches/ipatool.patch`, and copies `patches/ipatool-cache_runtime_android.go` into place.
3. Runs `gomobile bind` in `mobile/` and writes `android/app/libs/ipatool.aar`.
4. Decodes the fixed signing key, then runs `gradle :app:assembleDebug`.
   Output: `android/app/build/outputs/apk/debug/app-debug.apk`.

Host tests of the wrapper (from `mobile/`):

```
go test ./...
IPATOOL_LIVE_CHARTS=1 go test -run TestRecommendationsLive ./...
```

## Credits

IPA Store is a front end built on other people's work. Many thanks to all of them.

- **[ipatool](https://github.com/majd/ipatool)** by [Majd Alfhaily](https://github.com/majd) and its [contributors](https://github.com/majd/ipatool/graphs/contributors), under the MIT License.
  ipatool does the real work with Apple: signing in, searching the App Store, getting licenses and downloading `.ipa` files. IPA Store would not exist without it.
- **[Unicorn Engine](https://github.com/unicorn-engine/unicorn)** by Nguyen Anh Quynh and the [Unicorn contributors](https://github.com/unicorn-engine/unicorn/graphs/contributors), under the GNU GPL v2.
  Unicorn is a CPU emulator. Apple's SAP signing code runs inside it, and it is built for Android as `libunicorn.so`.
- **[iDroid](https://github.com/tiann/iDroid)** by [tiann](https://github.com/tiann) and its contributors.
  iDroid installs and runs the iOS apps that IPA Store downloads. The **Send to iDroid** handoff is built for it.
- **[Kotlin](https://kotlinlang.org/)**, **[Jetpack Compose](https://developer.android.com/jetpack/compose)**, **[Material 3](https://m3.material.io/)** and **[AndroidX](https://developer.android.com/jetpack/androidx)** by JetBrains and Google, under the Apache License 2.0.
- **[Coil](https://github.com/coil-kt/coil)** by the Coil contributors, under the Apache License 2.0, for loading app icons and screenshots.
- **[OkHttp](https://github.com/square/okhttp)** by Square, Inc., under the Apache License 2.0, the HTTP client under Coil.
- **[kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines)** by JetBrains, under the Apache License 2.0.
- **[gomobile](https://pkg.go.dev/golang.org/x/mobile)** by The Go Authors, under the BSD 3-Clause License, which binds the Go code of ipatool for Android.
- **Go libraries used by ipatool and the wrapper**, each under its own license: [zerolog](https://github.com/rs/zerolog) by Olivier Poitrey, [Cobra](https://github.com/spf13/cobra) by Steve Francia, [progressbar](https://github.com/schollz/progressbar) by Zack Scholl, and the other modules listed in `mobile/go.mod` and in ipatool's `go.mod`.

The IPA Store app, name and logo are by [skoped](https://github.com/skoped).

## License

MIT. See [`LICENSE`](LICENSE).

The app contains code from ipatool (MIT) and links to Unicorn (GNU GPL v2), which keeps its own license.
See the Credits above for the other projects and their licenses.
