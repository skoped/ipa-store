# ipatool-android

A minimal Android app for [ipatool](https://github.com/majd/ipatool).

Use it to sign in with an Apple ID, search the App Store, and download `.ipa`
files. It is a debug build for testing, not a store release.

## Download

1. Open the [v0.1.0 release](../../releases/tag/v0.1.0).
2. Download `app-debug.apk`.
3. Uninstall the old IPA Tool app first. Every CI build uses a new debug key.
4. Install the APK. Allow install from unknown sources if Android asks.

The app needs Android 7.0 (API 24) or newer and an ARM64 device.

## Use

1. Enter your Apple ID and password and tap "Sign in". If Apple asks for a
   two-factor code, enter it.
   The first sign in downloads Apple's signing runtime into the app cache.
   This can take some minutes.
2. Type an app name and tap "Search".
3. Tap an app in the results.
4. Tap "Download .ipa". The file is saved in
   `Android/data/com.ipatool.gui/files/downloads/`.
   To download an app that your Apple ID does not own yet, turn on
   "Get free license" first. Paid apps cannot be acquired.

## Layout

- `android/`: Gradle project.
  - `app/src/main/java/com/ipatool/gui/MainActivity.kt`: the Compose UI.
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
  - `ipatool_test.go`, `dns_test.go`: host tests.
- `patches/`: changes needed for Android.
  - `ipatool.patch`: ipatool build tag change. Applied to ipatool commit
    `c06da8805a2093484781bdcf39d9995a6362b530`.
  - `ipatool-cache_runtime_android.go`: new file for ipatool. It reads the
    path of `libunicorn.so` from the `IPATOOL_UNICORN_LIBRARY` env variable.
  - `unicorn-android.patch`: Unicorn 2.1.4 changes. The JIT write-protect
    code now also builds for Android.
- `scripts/build-android.sh`: builds all parts and the APK.

## Build steps

Tools used: Go 1.27, JDK 17, Gradle 8.13, Android SDK 35 with NDK 27.2,
CMake 3.22, and gomobile/gobind in `~/go/bin`.

Set `ANDROID_HOME`, `ANDROID_NDK_HOME` and `JAVA_HOME`, then run from the
repo root:

```
scripts/build-android.sh
```

The script does these steps:

1. Downloads Unicorn 2.1.4, applies `patches/unicorn-android.patch`, and
   cross-compiles `libunicorn.so` for arm64-v8a with the NDK.
   Copies it to `android/app/src/main/jniLibs/arm64-v8a/`.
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
- `libunicorn.so` exports `uc_open`, `uc_mem_map`, `uc_ctl`, `uc_emu_start`.

## What was NOT checked

- The app was NOT run on a device or emulator. The build machine has no KVM,
  so no Android emulator can start. Real sign in, search, and download
  against Apple servers are not tested.
- Unicorn was cross-compiled and its symbols were checked, but it was not
  executed on an ARM64 Android system.

## License

MIT. See `LICENSE`. The app contains code from ipatool and Unicorn.
