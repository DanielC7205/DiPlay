#!/usr/bin/env bash
# Sets DIPLAY_VERSION_CODE / DIPLAY_VERSION_NAME for FYT publish builds (work/ state is gitignored).
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PROP="$ROOT_DIR/work/fyt-version.properties"
GRADLE="$ROOT_DIR/mobile/build.gradle.kts"

read_gradle_version() {
  local from_elvis
  from_elvis="$(sed -n 's/.*versionCode = .*?: \([0-9][0-9]*\).*/\1/p' "$GRADLE" | head -1)"
  if [[ -n "$from_elvis" ]]; then
    printf '%s' "$from_elvis"
    return 0
  fi
  sed -n 's/^[[:space:]]*versionCode = \([0-9][0-9]*\).*/\1/p' "$GRADLE" | head -1
}

read_gradle_name() {
  local from_elvis
  from_elvis="$(sed -n 's/.*versionName = .*?: "\([^"]*\)".*/\1/p' "$GRADLE" | head -1)"
  if [[ -n "$from_elvis" ]]; then
    printf '%s' "$from_elvis"
    return 0
  fi
  sed -n 's/^[[:space:]]*versionName = "\([^"]*\)".*/\1/p' "$GRADLE" | head -1
}

if [[ "${FYT_AUTO_BUMP_VERSION:-1}" != "1" ]]; then
  if [[ -z "${DIPLAY_VERSION_CODE:-}" ]]; then
    export DIPLAY_VERSION_CODE="$(read_gradle_version)"
  fi
  if [[ -z "${DIPLAY_VERSION_NAME:-}" ]]; then
    export DIPLAY_VERSION_NAME="$(read_gradle_name)"
  fi
  exit 0
fi

mkdir -p "$ROOT_DIR/work"
base_vc="$(read_gradle_version)"
base_vn="$(read_gradle_name)"
[[ -n "$base_vc" ]] || { echo "[fyt] Could not read versionCode from $GRADLE" >&2; exit 1; }
[[ -n "$base_vn" ]] || { echo "[fyt] Could not read versionName from $GRADLE" >&2; exit 1; }

fyt_build=0
last_vc="$base_vc"
if [[ -f "$PROP" ]]; then
  # shellcheck disable=SC1090
  source "$PROP"
  last_vc="${versionCode:-$last_vc}"
  fyt_build="${fytBuild:-$fyt_build}"
fi

next_vc=$((last_vc + 1))
if [[ ! -f "$PROP" ]]; then
  # First FYT publish: always above upstream default in build.gradle.kts.
  next_vc=$((base_vc + 1))
fi
fyt_build=$((fyt_build + 1))
# Strip any prior -fyt.N from upstream name so we do not chain suffixes.
upstream_vn="${base_vn%-fyt.*}"
next_vn="${upstream_vn}-fyt.${fyt_build}"

{
  echo "versionCode=$next_vc"
  echo "versionName=$next_vn"
  echo "fytBuild=$fyt_build"
} > "$PROP"

export DIPLAY_VERSION_CODE="$next_vc"
export DIPLAY_VERSION_NAME="$next_vn"
echo "[fyt] Auto-bump → versionCode=$next_vc versionName=$next_vn (saved $PROP)"