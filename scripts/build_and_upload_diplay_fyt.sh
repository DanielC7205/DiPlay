#!/usr/bin/env bash
# Build DiPlay mobile APK for FYT and upload to APK Host (app id 10 by default).
#
# Usage:
#   export DIPLAY_AUTH_ASSETS_DIR=/path/to/offline-mfi   # for standalone debug with MFi
#   export ANDROID_KEYSTORE_PATH=...                     # release signing
#   ./scripts/build_and_upload_diplay_fyt.sh
#
# Env:
#   BUILD_VARIANT=release|standaloneDebug   default: release
#   SKIP_UPLOAD=1
#   OUT_DIR                                 default: work/output
#   APK_HOST_APP_ID                         default: 10
#   APK_HOST_SLUG                           default: diplay-fyt
#   APK_HOST_CHANGELOG
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

if [[ -z "${BUILD_VARIANT:-}" ]]; then
  if [[ -n "${ANDROID_KEYSTORE_PATH:-}" && -f "${ANDROID_KEYSTORE_PATH}" ]]; then
    BUILD_VARIANT=release
  else
    BUILD_VARIANT=standaloneDebug
    echo "[*] No ANDROID_KEYSTORE_PATH — using BUILD_VARIANT=standaloneDebug (package: com.shihab.diplay.hudtest)"
    echo "[*] For in-place upgrade as com.shihab.diplay, set ANDROID_KEYSTORE_PATH and BUILD_VARIANT=release"
  fi
fi

OUT_DIR="${OUT_DIR:-$ROOT_DIR/work/output}"
OUTPUT_BASENAME="${OUTPUT_BASENAME:-diplay-fyt}"
mkdir -p "$OUT_DIR"

if [[ "$BUILD_VARIANT" == "standaloneDebug" ]]; then
  if [[ -z "${DIPLAY_AUTH_ASSETS_DIR:-}" ]]; then
    echo "standaloneDebug requires DIPLAY_AUTH_ASSETS_DIR pointing at offline-mfi (identity.pk8 + certificate.p7b)" >&2
    echo "Example: DIPLAY_AUTH_ASSETS_DIR=/path/to/offline-mfi ./scripts/build_and_upload_diplay_fyt.sh" >&2
    exit 1
  fi
  if [[ ! -f "${DIPLAY_AUTH_ASSETS_DIR}/offline-mfi/identity.pk8" || ! -f "${DIPLAY_AUTH_ASSETS_DIR}/offline-mfi/certificate.p7b" ]]; then
    echo "DIPLAY_AUTH_ASSETS_DIR must contain offline-mfi/identity.pk8 and offline-mfi/certificate.p7b" >&2
    exit 1
  fi
  export DIPLAY_AUTH_ASSETS_DIR
  echo "[*] Building :mobile:assembleStandaloneDebug"
  ./gradlew :mobile:assembleStandaloneDebug --no-daemon
  APK="$(find "$ROOT_DIR/mobile/build/outputs/apk/debug" -name 'mobile-debug.apk' -type f 2>/dev/null | sort | tail -1)"
else
  if [[ -z "${ANDROID_KEYSTORE_PATH:-}" || ! -f "${ANDROID_KEYSTORE_PATH}" ]]; then
    echo "Release build needs ANDROID_KEYSTORE_PATH (or omit it to use standaloneDebug)" >&2
    exit 1
  fi
  if [[ -n "${DIPLAY_AUTH_ASSETS_DIR:-}" ]]; then
    export DIPLAY_AUTH_ASSETS_DIR
    echo "[*] Bundling MFi assets from DIPLAY_AUTH_ASSETS_DIR"
  fi
  echo "[*] Building :mobile:assembleRelease :mobile:assembleFytPlatform"
  ./gradlew :mobile:assembleRelease :mobile:assembleFytPlatform --no-daemon
  APK="$(find "$ROOT_DIR/mobile/build/outputs/apk/release" -name '*-release*.apk' -type f 2>/dev/null | sort | tail -1)"
  PLATFORM_APK="$(find "$ROOT_DIR/mobile/build/outputs/apk/fytPlatform" -name '*-fytPlatform*.apk' -type f 2>/dev/null | sort | tail -1)"
fi

if [[ -z "$APK" || ! -f "$APK" ]]; then
  echo "APK not found after build" >&2
  exit 1
fi

DEST="$OUT_DIR/${OUTPUT_BASENAME}-signed.apk"
cp -f "$APK" "$DEST"
echo "[*] Built: $DEST"
if [[ -n "${PLATFORM_APK:-}" && -f "$PLATFORM_APK" ]]; then
  PLATFORM_DEST="$OUT_DIR/${OUTPUT_BASENAME}-platform-signed.apk"
  cp -f "$PLATFORM_APK" "$PLATFORM_DEST"
  echo "[*] Built: $PLATFORM_DEST"
fi

if [[ "${SKIP_UPLOAD:-0}" == "1" ]]; then
  echo "[*] Skipping upload (SKIP_UPLOAD=1)"
  exit 0
fi

CHANGELOG="${APK_HOST_CHANGELOG:-}"
if [[ -z "$CHANGELOG" ]] && git -C "$ROOT_DIR" rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  CHANGELOG="$(git -C "$ROOT_DIR" log -1 --pretty=format:'%s%n%n%b' 2>/dev/null || true)"
fi

APK_HOST_APP_ID="${APK_HOST_APP_ID:-10}" \
  APK_HOST_SLUG="${APK_HOST_SLUG:-diplay-fyt}" \
  APK_HOST_CHANGELOG="$CHANGELOG" \
  "$ROOT_DIR/scripts/apk_host_upload.sh" "$DEST"

if [[ -n "${PLATFORM_DEST:-}" && -f "$PLATFORM_DEST" ]]; then
  # Own listing. App id 10 is the normal com.shihab.diplay release.
  APK_HOST_APP_ID="" \
    APK_HOST_SLUG="${APK_HOST_PLATFORM_SLUG:-diplay-fyt-platform}" \
    APK_HOST_APP_NAME="${APK_HOST_PLATFORM_NAME:-DiPlay Platform}" \
    APK_HOST_CHANGELOG="$CHANGELOG" \
    "$ROOT_DIR/scripts/apk_host_upload.sh" "$PLATFORM_DEST"
fi