# ipatool-android

A minimal Android app for [ipatool](https://github.com/majd/ipatool).
It has three features: sign in, search, and download.

The app is Kotlin and Jetpack Compose. The Go code of ipatool is compiled
into `libgojni.so` with `gomobile bind`. Unicorn (the x86 emulator used by
Apple's SAP signing code) is built as `libunicorn.so`.

## Download

Get `app-debug.apk` from the [Releases page](releases/latest).

The `Build APK` workflow (Actions tab) builds the APK and attaches it to the
release. You can also get it from the workflow run: open the run and download
the `app-debug-apk` artifact.

The APK supports arm64-v8a only (a 64-bit ARM phone). Install it with:

```
adb install app-debug.apk
```

Or copy the APK to the phone and open it. You must allow install from
unknown sources.

## Use

1. Open "IPA Tool". Enter your Apple ID and password. Tap "Sign in".
2. If Apple asks for a 2FA code, enter the 6-digit code. Tap "Verify code".
   The first sign-in can take several minutes: ipatool downloads Apple's
   signing runtime and saves it in the app cache.
3. Type an app name. Tap "Search".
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
  - `ipatool_test.go`: host test for the no-account paths.
- `patches/`: changes needed for Android.
  - `ipatool.patch`: ipatool build tag change. Applied to ipatool commit
    `c06da8805a2093484781bdcf39d9995a6362b530`.
  - `ipatool-cache_runtime_android.go`: new file for ipatool. It reads the
    path of `libunicorn.so` from the `IPATOOL_UNICORN_LIBRARY` env variable.
  - `unicorn-android.patch`: Unicorn 2.1.4 changes. The JIT write-protect
    code now also builds for Android.
- `scripts/build-android.sh`: builds all parts and the APK.
- `.github/workflows/build-apk.yml`: CI build. Runs the script and attaches
  the APK to the release.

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

The script needs network access. It was run on Ubuntu with the tools above
and exited with code 0.

Host test of the wrapper (from `mobile/`):

```
go test ./...
```

## What was checked

- Host test of the wrapper (`go test ./...`): pass. It covers init, empty
  account, "sign in first" errors, and empty login input.
- `scripts/build-android.sh` on a Linux host: exit code 0. The APK contains
  `lib/arm64-v8a/libgojni.so` and `lib/arm64-v8a/libunicorn.so`. It exports
  the JNI functions `Mobile_init`, `accountInfo`, `login`, `logout`,
  `search`, `download`.
- `libunicorn.so` exports `uc_open`, `uc_mem_map`, `uc_ctl`, `uc_emu_start`.

## What was NOT checked

- The app was NOT run on a device or emulator. The build machine has no KVM,
  so no Android emulator can start. Real sign in, search, and download
  against Apple servers are not tested.
- Unicorn was cross-compiled and its symbols were checked, but it was not
  executed on an ARM64 Android system.
- The `Build APK` workflow was not run before the first push. Check the
  Actions tab for the result.

## License

MIT. See `LICENSE`. The app contains code from ipatool and Unicorn.
