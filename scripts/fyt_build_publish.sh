#!/usr/bin/env bash
# One-shot: build com.shihab.diplay release for FYT and publish to APK Host (app id 10).
#
# Setup once (gitignored):
#   cp scripts/fyt-local.env.example scripts/fyt-local.env    # signing + MFi paths
#   cp tools/apk-host/.env.example tools/apk-host/.env        # host URL + admin password
#
# Run:
#   ./scripts/fyt_build_publish.sh
#
# Options (env):
#   FYT_AUTO_BUMP_VERSION=1   default; bumps versionCode + -fyt.N name each run (work/fyt-version.properties)
#   DIPLAY_VERSION_CODE       set explicitly to skip auto logic (with FYT_AUTO_BUMP_VERSION=0)
#   SKIP_UPLOAD=1          build only
#   SKIP_SECRET_GUARD=1    skip staged-files check (not recommended)
#   OUT_DIR                default work/output
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

# shellcheck disable=SC1091
source "$ROOT_DIR/scripts/load_fyt_build_env.sh"

if [[ "${SKIP_SECRET_GUARD:-0}" != "1" ]] && git -C "$ROOT_DIR" rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  if git -C "$ROOT_DIR" diff --cached --name-only 2>/dev/null | grep -qE \
    '^(\.env$|tools/apk-host/\.env$|scripts/fyt-local\.env$|.*\.(jks|keystore|pk8|p7b|pem|key)$)|^diplay-(report|settings)\.txt$'; then
    echo "[fyt] Refusing to build: staged files look like secrets or local diagnostics." >&2
    echo "[fyt] Unstage them before publishing a public fork build." >&2
    exit 1
  fi
fi

if [[ -z "${ANDROID_KEYSTORE_PATH:-}" || ! -f "${ANDROID_KEYSTORE_PATH}" ]]; then
  echo "[fyt] Set ANDROID_KEYSTORE_PATH in scripts/fyt-local.env (release → com.shihab.diplay)." >&2
  exit 1
fi

if [[ -z "${DIPLAY_AUTH_ASSETS_DIR:-}" ]]; then
  echo "[fyt] Set DIPLAY_AUTH_ASSETS_DIR in scripts/fyt-local.env (offline-mfi assets)." >&2
  exit 1
fi

for f in "${DIPLAY_AUTH_ASSETS_DIR}/offline-mfi/identity.pk8" "${DIPLAY_AUTH_ASSETS_DIR}/offline-mfi/certificate.p7b"; do
  if [[ ! -f "$f" ]]; then
    echo "[fyt] Missing MFi file: $f" >&2
    exit 1
  fi
done

export DIPLAY_AUTH_ASSETS_DIR
export BUILD_VARIANT=release
export ANDROID_KEYSTORE_PATH
export ANDROID_KEYSTORE_PASSWORD="${ANDROID_KEYSTORE_PASSWORD:-}"
export ANDROID_KEY_ALIAS="${ANDROID_KEY_ALIAS:-android}"
export ANDROID_KEY_PASSWORD="${ANDROID_KEY_PASSWORD:-${ANDROID_KEYSTORE_PASSWORD:-}}"

if [[ -z "${APK_HOST_BASE_URL:-}" ]]; then
  echo "[fyt] Set APK_HOST_BASE_URL or BASE_URL in tools/apk-host/.env" >&2
  if [[ "${SKIP_UPLOAD:-0}" == "1" ]]; then
    export SKIP_UPLOAD=1
  else
    exit 1
  fi
fi

if [[ "${SKIP_UPLOAD:-0}" != "1" && -z "${APK_HOST_PASSWORD:-}" ]]; then
  echo "[fyt] Set APK_HOST_PASSWORD or ADMIN_PASSWORD in tools/apk-host/.env" >&2
  exit 1
fi

# shellcheck disable=SC1091
source "$ROOT_DIR/scripts/bump_fyt_version.sh"

echo "[fyt] Building com.shihab.diplay (app 10) and com.shihab.diplay.platform (own listing)"
exec "$ROOT_DIR/scripts/build_and_upload_diplay_fyt.sh"