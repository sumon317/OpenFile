#!/usr/bin/env bash
# Fast development loop for OpenFile.
#
# Usage:
#   ./dev-loop.sh              # build x86_64 debug APK, install, relaunch the app
#   ./dev-loop.sh --watch      # same, then rebuild+reinstall on every source change
#   ./dev-loop.sh arm64-v8a    # build a different ABI
#
# Keeps the Gradle daemon and configuration cache warm, builds a single ABI and
# reinstalls the universal debug APK - much faster than a full build for small changes.
set -uo pipefail

REPO_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SDK_DIR="${ANDROID_HOME:-/home/sumon/Android/Sdk}"
JAVA_DIR="/home/sumon/.sdkman/candidates/java/21.0.13.1+2-tem"
LOCAL_PROPS="$REPO_DIR/local.properties"
APK="$REPO_DIR/app/build/intermediates/apk/debug/app-universal-debug.apk"
PACKAGE="com.openfile.manager"
ACTIVITY="$PACKAGE/com.example.MainActivity"

WATCH=0
ABI="x86_64"
for arg in "$@"; do
  case "$arg" in
    --watch) WATCH=1 ;;
    *) ABI="$arg" ;;
  esac
done

export JAVA_HOME="$JAVA_DIR"
ORIGINAL_PROPS="$(cat "$LOCAL_PROPS" 2>/dev/null || true)"
MARKER="$(mktemp)"
cleanup() {
  rm -f "$MARKER"
  if [ -n "$ORIGINAL_PROPS" ]; then
    printf '%s\n' "$ORIGINAL_PROPS" > "$LOCAL_PROPS"
  else
    rm -f "$LOCAL_PROPS"
  fi
}
trap cleanup EXIT
printf 'sdk.dir=%s\n' "$SDK_DIR" > "$LOCAL_PROPS"

build_install() {
  local start
  start=$(date +%s)
  echo "==> Building (ABI $ABI)..."
  if ! (cd "$REPO_DIR" && ./gradlew :app:assembleDebug -Pandroid.injected.build.abi="$ABI" -q); then
    echo "!! Build failed"
    return 1
  fi
  if adb get-state >/dev/null 2>&1; then
    echo "==> Installing + relaunching..."
    if adb install -r -t "$APK" >/dev/null; then
      adb shell am force-stop "$PACKAGE"
      adb shell am start -n "$ACTIVITY" >/dev/null
      echo "==> Ready in $(( $(date +%s) - start ))s"
    else
      echo "!! Install failed"
    fi
  else
    echo "==> No device/emulator connected - APK at $APK"
  fi
  touch "$MARKER"
}

build_install

if [ "$WATCH" = 1 ]; then
  echo "==> Watching app/src for changes (Ctrl+C to stop)..."
  while true; do
    sleep 2
    changed=$(find "$REPO_DIR/app/src" -type f \
      \( -name '*.kt' -o -name '*.xml' -o -name '*.kts' \) -newer "$MARKER" 2>/dev/null | head -1)
    if [ -n "$changed" ]; then
      sleep 1 # debounce bursts of saves
      echo "==> Change: ${changed#"$REPO_DIR"/}"
      build_install
    fi
  done
fi
