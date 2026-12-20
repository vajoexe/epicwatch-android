#!/usr/bin/env bash
set -Eeuo pipefail

# Project-local Android build environment. No root access or system-wide
# Java/Android SDK changes are required.
ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
TOOLS="$ROOT/.epicwatch-build"
JDK_DIR="$TOOLS/jdk-17"
GRADLE_VERSION="8.13"
GRADLE_DIR="$TOOLS/gradle-$GRADLE_VERSION"
ANDROID_HOME="$TOOLS/android-sdk"
SDK_TOOLS_REVISION="11076708"
SDKMANAGER="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
TMP="$TOOLS/tmp"

for cmd in curl unzip tar sha256sum python3 find; do
    command -v "$cmd" >/dev/null 2>&1 || {
        printf 'Missing required host utility: %s\n' "$cmd" >&2
        exit 1
    }
done

if [[ "$(uname -s)" != "Linux" || "$(uname -m)" != "x86_64" ]]; then
    echo "This bootstrap currently supports Linux x86_64." >&2
    exit 1
fi

mkdir -p "$TOOLS" "$TMP"
cleanup() {
    if [[ -n "${LOCAL_PROPERTIES_BACKUP:-}" && -f "$LOCAL_PROPERTIES_BACKUP" ]]; then
        cp -p "$LOCAL_PROPERTIES_BACKUP" "$ROOT/local.properties"
    elif [[ "${CREATED_LOCAL_PROPERTIES:-0}" == "1" ]]; then
        rm -f "$ROOT/local.properties"
    fi
    rm -rf "$TMP"
}
trap cleanup EXIT

# Download a pinned Temurin JDK 17 build and verify its published SHA-256.
if [[ ! -x "$JDK_DIR/bin/java" ]]; then
    echo "==> Downloading Temurin JDK 17"
    META="$(curl -fsSL 'https://api.adoptium.net/v3/assets/latest/17/hotspot?architecture=x64&heap_size=normal&image_type=jdk&jvm_impl=hotspot&os=linux&vendor=eclipse')"
    read -r JDK_URL JDK_SHA < <(python3 -c '
import json, sys
assets = json.load(sys.stdin)
package = assets[0]["binary"]["package"]
print(package["link"], package["checksum"])
' <<< "$META")
    curl -fL --retry 3 "$JDK_URL" -o "$TMP/jdk.tar.gz"
    echo "$JDK_SHA  $TMP/jdk.tar.gz" | sha256sum -c -
    mkdir -p "$TMP/jdk"
    tar -xzf "$TMP/jdk.tar.gz" -C "$TMP/jdk"
    JDK_EXTRACTED="$(find "$TMP/jdk" -mindepth 1 -maxdepth 1 -type d -print -quit)"
    [[ -n "$JDK_EXTRACTED" ]] || { echo "Could not locate extracted JDK." >&2; exit 1; }
    rm -rf "$JDK_DIR"
    mv "$JDK_EXTRACTED" "$JDK_DIR"
fi

export JAVA_HOME="$JDK_DIR"
export PATH="$JAVA_HOME/bin:$PATH"
export ANDROID_HOME
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export GRADLE_USER_HOME="$TOOLS/gradle-home"

echo "==> Using $(java -version 2>&1 | head -n 1)"

# Download Gradle and verify it against the official distribution checksum.
if [[ ! -x "$GRADLE_DIR/bin/gradle" ]]; then
    echo "==> Downloading Gradle $GRADLE_VERSION"
    GRADLE_URL="https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip"
    curl -fL --retry 3 "$GRADLE_URL" -o "$TMP/gradle.zip"
    curl -fsSL "$GRADLE_URL.sha256" -o "$TMP/gradle.sha256"
    EXPECTED_GRADLE_SHA="$(tr -d '[:space:]' < "$TMP/gradle.sha256")"
    echo "$EXPECTED_GRADLE_SHA  $TMP/gradle.zip" | sha256sum -c -
    unzip -q "$TMP/gradle.zip" -d "$TMP"
    rm -rf "$GRADLE_DIR"
    mv "$TMP/gradle-$GRADLE_VERSION" "$GRADLE_DIR"
fi

# Use a pinned legacy command-line-tools release. Newer Android CLI wrappers
# have replaced sdkmanager behavior and are not needed for this build.
if [[ ! -x "$SDKMANAGER" ]]; then
    echo "==> Downloading Android command-line tools"
    SDK_ZIP="https://dl.google.com/android/repository/commandlinetools-linux-${SDK_TOOLS_REVISION}_latest.zip"
    curl -fL --retry 3 "$SDK_ZIP" -o "$TMP/android-cmdline-tools.zip"
    unzip -tq "$TMP/android-cmdline-tools.zip" >/dev/null
    unzip -q "$TMP/android-cmdline-tools.zip" -d "$TMP/android-tools"
    mkdir -p "$ANDROID_HOME/cmdline-tools"
    rm -rf "$ANDROID_HOME/cmdline-tools/latest"
    mv "$TMP/android-tools/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
fi

# The SDK is local to this checkout. Temporarily point AGP at it even if the
# machine has an older local.properties; restore that file after the build.
if [[ -f "$ROOT/local.properties" ]]; then
    LOCAL_PROPERTIES_BACKUP="$TMP/local.properties.backup"
    cp -p "$ROOT/local.properties" "$LOCAL_PROPERTIES_BACKUP"
else
    CREATED_LOCAL_PROPERTIES=1
fi
printf 'sdk.dir=%s\n' "$ANDROID_HOME" > "$ROOT/local.properties"

echo "==> Accept/confirm Android SDK licenses (first run only)"
"$SDKMANAGER" --sdk_root="$ANDROID_HOME" --licenses

echo "==> Installing Android SDK Platform 36 and Build Tools 35.0.0"
"$SDKMANAGER" --sdk_root="$ANDROID_HOME" \
    "platforms;android-36" \
    "build-tools;35.0.0"

echo "==> Running unit tests and building the debug APK"
"$GRADLE_DIR/bin/gradle" --no-daemon \
    :app:testDebugUnitTest \
    :app:assembleDebug

SOURCE_APK="$ROOT/app/build/outputs/apk/debug/app-debug.apk"
[[ -f "$SOURCE_APK" ]] || { echo "Build finished without producing the expected APK." >&2; exit 1; }
cp "$SOURCE_APK" "$ROOT/EpicWatch.apk.tmp"
mv "$ROOT/EpicWatch.apk.tmp" "$ROOT/EpicWatch.apk"

echo
echo "Build successful: $ROOT/EpicWatch.apk"
