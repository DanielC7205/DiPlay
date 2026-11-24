#!/usr/bin/env bash
# Source local-only env for FYT builds. Safe to call from other scripts; does not print secrets.
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

load_env_file() {
  local file="$1"
  [[ -f "$file" ]] || return 0
  set -a
  set +u
  # shellcheck disable=SC1090
  source "$file"
  set -u
  set +a
}

load_env_file "$ROOT_DIR/tools/apk-host/.env"
load_env_file "$ROOT_DIR/scripts/fyt-local.env"

# Host upload script accepts either name.
if [[ -z "${APK_HOST_BASE_URL:-}" && -n "${BASE_URL:-}" ]]; then
  export APK_HOST_BASE_URL="$BASE_URL"
fi
if [[ -z "${APK_HOST_PASSWORD:-}" && -n "${ADMIN_PASSWORD:-}" ]]; then
  export APK_HOST_PASSWORD="$ADMIN_PASSWORD"
fi
if [[ -z "${APK_HOST_USERNAME:-}" && -n "${ADMIN_USERNAME:-}" ]]; then
  export APK_HOST_USERNAME="$ADMIN_USERNAME"
fi

export APK_HOST_APP_ID="${APK_HOST_APP_ID:-10}"
export APK_HOST_SLUG="${APK_HOST_SLUG:-diplay-fyt}"