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

BUILD_VARIANT="${BUILD_VARIANT:-release}"
OUT_DIR="${OUT_DIR:-$ROOT_DIR/work/output}"
OUTPUT_BASENAME="${OUTPUT_BASENAME:-diplay-fyt}"
mkdir -p "$OUT_DIR"

if [[ "$BUILD_VARIANT" == "standaloneDebug" ]]; then
  echo "[*] Building :mobile:assembleStandaloneDebug"
  ./gradlew :mobile:assembleStandaloneDebug --no-daemon
  APK="$(find "$ROOT_DIR/mobile/build/outputs/apk/debug" -name 'mobile-debug.apk' -type f 2>/dev/null | sort | tail -1)"
else
  if [[ -z "${ANDROID_KEYSTORE_PATH:-}" || ! -f "${ANDROID_KEYSTORE_PATH}" ]]; then
    echo "Release build needs ANDROID_KEYSTORE_PATH (or set BUILD_VARIANT=standaloneDebug)" >&2
    exit 1
  fi
  echo "[*] Building :mobile:assembleRelease"
  ./gradlew :mobile:assembleRelease --no-daemon
  APK="$(find "$ROOT_DIR/mobile/build/outputs/apk/release" -name '*-release*.apk' -type f 2>/dev/null | sort | tail -1)"
fi

if [[ -z "$APK" || ! -f "$APK" ]]; then
  echo "APK not found after build" >&2
  exit 1
fi

DEST="$OUT_DIR/${OUTPUT_BASENAME}-signed.apk"
cp -f "$APK" "$DEST"
echo "[*] Built: $DEST"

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