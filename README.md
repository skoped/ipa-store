# ipatool-android

A minimal Android app for [ipatool](https://github.com/majd/ipatool).
It has three features: sign in, search, and download.

The app is Kotlin and Jetpack Compose, with a Material 3 Expressive UI and
Material You (monet) colors on Android 12 and newer. The Go code of ipatool
is compiled into `libgojni.so` with `gomobile bind`. Unicorn (the CPU emulator
used by Apple's SAP signing code) is built as `libunicorn.so` with ARM64
(aarch64) support only.

## Download

Get `app-debug.apk` from the [Releases page](releases/latest).

The APK supports arm64-v8a only (a 64-bit ARM phone). Install it with:

```
adb install app-debug.apk
```

Or copy the APK to the phone and open it. You must allow install from
unknown sources.

## Use

1. Open "IPA Tool". Go to the **Settings** tab. Enter your Apple ID and
   password. Tap "Sign in".
2. If Apple asks for a 2FA code, enter the 6-digit code. Tap "Verify code".
   The first sign-in can take several minutes: ipatool downloads Apple's
   signing runtime and saves it in the app cache.
3. In the **Search** tab, type an app name. Tap "Search" (or the keyboard
   search key). Each result shows the app icon, name, bundle ID, and version.
4. Tap "Download .ipa". The file is saved in
   `Android/data/com.ipatool.gui/files/downloads/`.
   To download an app that your Apple ID does not own yet, turn on
   "Get free license" before you download. Paid apps cannot be acquired.
5. After the download, tap **Send to iDroid**. If [iDroid](https://github.com/tiann/iDroid)
   is installed, the app sends the `.ipa` to iDroid and iDroid opens the
   install screen. If iDroid is not installed, the Android share menu opens
   instead, so you can pick iDroid or another app.

Settings also has a **Wallpaper colors** switch. It turns the Material You
dynamic colors on or off (Android 12 and newer).

## Layout

- `android/`: Gradle project.
  - `app/src/main/java/com/ipatool/gui/MainActivity.kt`: the Compose UI.
    It has two tabs: Search and Settings.
  - `app/src/main/res/drawable/`: vector icons.
  - `app/src/main/res/xml/file_paths.xml`: FileProvider paths for
    `downloads/`, used to send an `.ipa` to iDroid or other apps.
  - The prebuilt `app/libs/ipatool.aar` and
    `app/src/main/jniLibs/arm64-v8a/libunicorn.so` are not in git.
    Run `scripts/build-android.sh` to make them.
- `mobile/`: gomobile wrapper (Go). Exports `Init`, `AccountInfo`, `Login`,
  `Logout`, `Search`, `Download` and the `Progress` callback.
  - It uses a file keychain in the app's private state directory.
  - It uses a stable random MAC address if Android hides the real one.
  - It sets `TMPDIR` to a folder in the app cache, because
    `/data/local/tmp` is not writable.
  - `dns.go`: if the phone's DNS fails for a name (some networks block
    `updates.cdn-apple.com`), it asks a DNS-over-HTTPS server by IP address.
  - `Search` also returns an icon URL (`artworkUrl`) for each app.
  - `ipatool_test.go`, `dns_test.go`: host tests.
- `patches/`: changes needed for Android.
  - `ipatool.patch`: ipatool build tag change, and an `ArtworkURL` field on
    the search result. Applied to ipatool commit
    `c06da8805a2093484781bdcf39d9995a6362b530`.
  - `ipatool-cache_runtime_android.go`: new file for ipatool. It reads the
    path of `libunicorn.so` from the `IPATOOL_UNICORN_LIBRARY` env variable.
  - `unicorn-android.patch`: Unicorn 2.1.4 changes. The JIT write-protect
    code now also builds for Android.
- `scripts/build-android.sh`: builds all parts and the APK.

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
4. Runs `gradle :app:assembleDebug`.
   Output: `android/app/build/outputs/apk/debug/app-debug.apk`.

Host test of the wrapper (from `mobile/`):

```
go test ./...
```

## What was checked

- Host test of the wrapper (`go test ./...`): pass. It covers init, empty
  account, "sign in first" errors, empty login input, and the DNS fallback
  with a local fake DoH server. The real DoH servers were checked on the host
  with `IPATOOL_LIVE_DOH=1 go test -run TestDNSFallbackLive ./...`.
- `gradle :app:assembleDebug`: pass. The APK contains `lib/arm64-v8a/libgojni.so`
  and `lib/arm64-v8a/libunicorn.so`. It exports the JNI functions
  `Mobile_init`, `accountInfo`, `login`, `logout`, `search`, `download`.
- `libunicorn.so` exports `uc_open`, `uc_mem_map`, `uc_ctl`, `uc_emu_start`,
  and contains the ARM64 engine (`uc_init_aarch64`). Early builds used
  `-DUNICORN_ARCH=x86` by mistake, so `uc_open` failed with `UC_ERR_ARCH`.
- Version 0.2.0 builds. It adds the Material 3 Expressive UI, app icons,
  the Settings tab, Material You colors, and Send to iDroid.

## What was NOT checked

- The app was NOT run on a device or emulator. The build machine has no KVM,
  so no Android emulator can start. Real sign in, search, download, app icon
  loading, and Send to iDroid are not tested on a phone.
- Unicorn was cross-compiled and its symbols were checked, but it was not
  executed on an ARM64 Android system.

## License

MIT. See `LICENSE`. The app contains code from ipatool and Unicorn.
