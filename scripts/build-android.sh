#!/usr/bin/env bash
# Build the ipatool core for Android (arm64-v8a) and the debug APK.
# Run from the repo root. Needs Go, JDK 17, Gradle, Android SDK, NDK, CMake,
# gomobile and gobind.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
WORK="${WORK:-$ROOT/.work}"
IPATOOL_COMMIT=c06da8805a2093484781bdcf39d9995a6362b530
UNICORN_VERSION=2.1.4

: "${ANDROID_HOME:?set ANDROID_HOME}"
: "${ANDROID_NDK_HOME:?set ANDROID_NDK_HOME}"
: "${JAVA_HOME:?set JAVA_HOME}"
export PATH="$HOME/go/bin:$ANDROID_HOME/cmake/3.22.1/bin:$PATH"
export GOTOOLCHAIN="${GOTOOLCHAIN:-local}"

mkdir -p "$WORK"

# 1. Unicorn for Android.
if [ ! -d "$WORK/unicorn-$UNICORN_VERSION" ]; then
  curl -fsSL "https://github.com/unicorn-engine/unicorn/archive/refs/tags/$UNICORN_VERSION.tar.gz" \
    | tar -xz -C "$WORK"
fi
(cd "$WORK/unicorn-$UNICORN_VERSION" && patch -p1 --forward < "$ROOT/patches/unicorn-android.patch" || true)

cmake -S "$WORK/unicorn-$UNICORN_VERSION" -B "$WORK/unicorn-build" -G Ninja \
  -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-24 \
  -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=ON -DUNICORN_ARCH=aarch64 \
  -DUNICORN_BUILD_TESTS=OFF -DUNICORN_INSTALL=OFF
cmake --build "$WORK/unicorn-build" --target unicorn
mkdir -p "$ROOT/android/app/src/main/jniLibs/arm64-v8a"
cp "$WORK/unicorn-build/libunicorn.so" "$ROOT/android/app/src/main/jniLibs/arm64-v8a/libunicorn.so"

# 2. ipatool source with the Android patch.
if [ ! -d "$ROOT/ipatool/.git" ]; then
  git clone https://github.com/majd/ipatool.git "$ROOT/ipatool"
fi
git -C "$ROOT/ipatool" fetch --all
git -C "$ROOT/ipatool" checkout "$IPATOOL_COMMIT"
if ! git -C "$ROOT/ipatool" apply --reverse --check "$ROOT/patches/ipatool.patch" 2>/dev/null; then
  git -C "$ROOT/ipatool" apply "$ROOT/patches/ipatool.patch"
fi
if ! git -C "$ROOT/ipatool" apply --reverse --check "$ROOT/patches/ipatool-version-size.patch" 2>/dev/null; then
  git -C "$ROOT/ipatool" apply "$ROOT/patches/ipatool-version-size.patch"
fi
cp "$ROOT/patches/ipatool-cache_runtime_android.go" \
  "$ROOT/ipatool/internal/sap/unicorn/cache_runtime_android.go"

# 3. gomobile wrapper to AAR.
mkdir -p "$ROOT/android/app/libs"
(cd "$ROOT/mobile" && go mod tidy && \
  gomobile bind -target=android/arm64 -androidapi 24 \
    -javapkg=com.ipatool.gui -o "$ROOT/android/app/libs/ipatool.aar" .)

# 4. Debug APK, signed with the fixed update key.
if [ ! -f "$ROOT/android/app/ipatool.jks" ]; then
  base64 --decode "$ROOT/android/ipatool-keystore.b64" > "$ROOT/android/app/ipatool.jks"
fi
(cd "$ROOT/android" && gradle :app:assembleDebug --no-daemon)

echo "APK: $ROOT/android/app/build/outputs/apk/debug/app-debug.apk"
