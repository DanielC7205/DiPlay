#!/usr/bin/env bash
# Upload a signed DiPlay APK to the APK Host admin API.
#
# Env (or tools/apk-host/.env):
#   APK_HOST_BASE_URL     e.g. http://192.168.1.50:28765
#   APK_HOST_USERNAME     admin username (default: admin)
#   APK_HOST_PASSWORD     admin password
#   APK_HOST_APP_ID       optional fixed app id (DiPlay FYT release uses 10)
#   APK_HOST_SLUG         app slug (default: diplay-fyt)
#   APK_HOST_APP_NAME     name when creating a new app
#   APK_HOST_CHANGELOG    optional release notes
#
# Usage:
#   APK_HOST_APP_ID=10 ./scripts/apk_host_upload.sh mobile/build/outputs/apk/release/mobile-release.apk
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
APK_PATH="${1:-}"

if [[ -z "$APK_PATH" ]]; then
  echo "Usage: $0 <signed.apk>" >&2
  exit 1
fi
if [[ ! -f "$APK_PATH" ]]; then
  echo "APK not found: $APK_PATH" >&2
  exit 1
fi
if [[ "$APK_PATH" != /* ]]; then
  APK_PATH="$(cd "$(dirname "$APK_PATH")" && pwd)/$(basename "$APK_PATH")"
fi

find_android_build_tool() {
  local tool_name="$1"
  if command -v "$tool_name" >/dev/null 2>&1; then
    command -v "$tool_name"
    return 0
  fi
  local sdk_roots=(
    "${ANDROID_SDK_ROOT:-}"
    "${ANDROID_HOME:-}"
    "$HOME/Library/Android/sdk"
  )
  local root="" candidate=""
  for root in "${sdk_roots[@]}"; do
    [[ -z "$root" || ! -d "$root/build-tools" ]] && continue
    candidate="$(find "$root/build-tools" -type f -name "$tool_name" 2>/dev/null | sort | tail -n 1)"
    if [[ -n "$candidate" ]]; then
      echo "$candidate"
      return 0
    fi
  done
  return 1
}

APKSIGNER_BIN="$(find_android_build_tool apksigner || true)"
if [[ -n "$APKSIGNER_BIN" ]]; then
  if ! "$APKSIGNER_BIN" verify --verbose "$APK_PATH" >/dev/null 2>&1; then
    echo "APK is not signed or signature verification failed: $APK_PATH" >&2
    exit 1
  fi
  echo "[apk-host] signature OK"
else
  echo "[apk-host] warning: apksigner not found; skipping signature check" >&2
fi

# Caller exports win over tools/apk-host/.env so one script can upload two apps.
CALLER_APP_ID="${APK_HOST_APP_ID-__unset__}"
CALLER_SLUG="${APK_HOST_SLUG-__unset__}"
CALLER_APP_NAME="${APK_HOST_APP_NAME-__unset__}"

ENV_FILE="$ROOT_DIR/tools/apk-host/.env"
if [[ -f "$ENV_FILE" ]]; then
  set -a
  set +u
  # shellcheck disable=SC1090
  source "$ENV_FILE"
  set -u
  set +a
fi
[[ "$CALLER_APP_ID" != "__unset__" ]] && APK_HOST_APP_ID="$CALLER_APP_ID"
[[ "$CALLER_SLUG" != "__unset__" ]] && APK_HOST_SLUG="$CALLER_SLUG"
[[ "$CALLER_APP_NAME" != "__unset__" ]] && APK_HOST_APP_NAME="$CALLER_APP_NAME"

# tools/apk-host/.env often sets BASE_URL only (carlink stack).
BASE_URL="${APK_HOST_BASE_URL:-${BASE_URL:-}}"
USERNAME="${APK_HOST_USERNAME:-${ADMIN_USERNAME:-admin}}"
PASSWORD="${APK_HOST_PASSWORD:-${ADMIN_PASSWORD:-}}"
CHANGELOG="${APK_HOST_CHANGELOG:-}"
SLUG="${APK_HOST_SLUG:-diplay-fyt}"
APP_ID="${APK_HOST_APP_ID:-}"
COOKIE_JAR="$(mktemp)"
RESP_FILE="$(mktemp)"
trap 'rm -f "$COOKIE_JAR" "$RESP_FILE"' EXIT

if [[ -z "$BASE_URL" ]]; then
  echo "APK_HOST_BASE_URL or BASE_URL is required (see tools/apk-host/.env.example)" >&2
  exit 1
fi
if [[ -z "$PASSWORD" ]]; then
  echo "APK_HOST_PASSWORD or ADMIN_PASSWORD is required" >&2
  exit 1
fi

ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
AAPT_TOOL=""
for bt in "$ANDROID_HOME"/build-tools/*; do
  if [[ -x "$bt/aapt2" ]]; then
    AAPT_TOOL="$bt/aapt2"
  elif [[ -x "$bt/aapt" && -z "$AAPT_TOOL" ]]; then
    AAPT_TOOL="$bt/aapt"
  fi
done
if [[ -z "$AAPT_TOOL" ]]; then
  echo "aapt2/aapt not found under $ANDROID_HOME/build-tools" >&2
  exit 1
fi

BADGING="$("$AAPT_TOOL" dump badging "$APK_PATH" 2>/dev/null || true)"
if [[ -z "$BADGING" && "$AAPT_TOOL" == *aapt2 ]]; then
  echo "aapt2 dump badging failed for $APK_PATH" >&2
  exit 1
fi
PKG="$(printf '%s\n' "$BADGING" | sed -n "s/package: name='\([^']*\)'.*/\1/p" | head -1)"
VC="$(printf '%s\n' "$BADGING" | sed -n "s/.*versionCode='\([^']*\)'.*/\1/p" | head -1)"
VN="$(printf '%s\n' "$BADGING" | sed -n "s/.*versionName='\([^']*\)'.*/\1/p" | head -1)"

if [[ -z "$PKG" || -z "$VC" || -z "$VN" ]]; then
  echo "Could not read package/version from $APK_PATH" >&2
  exit 1
fi

echo "[apk-host] login $BASE_URL as $USERNAME"
LOGIN_JSON="$(U="$USERNAME" P="$PASSWORD" python3 -c 'import json, os; print(json.dumps({"username": os.environ["U"], "password": os.environ["P"]}))')"
LOGIN_CODE="$(curl -sS -c "$COOKIE_JAR" -o "$RESP_FILE" -w "%{http_code}" -X POST "$BASE_URL/api/admin/login" \
  -H "Content-Type: application/json" \
  -d "$LOGIN_JSON")"
if [[ "$LOGIN_CODE" != "200" ]]; then
  echo "[apk-host] login failed (HTTP $LOGIN_CODE): $(cat "$RESP_FILE")" >&2
  echo "[apk-host] Check ADMIN_PASSWORD / APK_HOST_PASSWORD in tools/apk-host/.env matches the server." >&2
  exit 1
fi

if [[ -z "$APP_ID" ]]; then
  echo "[apk-host] resolve app slug=$SLUG package=$PKG"
  APPS_JSON="$(curl -fsS -b "$COOKIE_JAR" "$BASE_URL/api/admin/apps")"
  APP_ID="$(python3 - "$APPS_JSON" "$SLUG" "$PKG" <<'PY'
import json, sys
apps = json.loads(sys.argv[1])
slug, pkg = sys.argv[2], sys.argv[3]
for a in apps:
    if a.get("slug") == slug or a.get("package_name") == pkg:
        print(a["id"])
        break
PY
)"
  if [[ -z "$APP_ID" ]]; then
    NAME="${APK_HOST_APP_NAME:-DiPlay FYT}"
    echo "[apk-host] create app slug=$SLUG name=$NAME"
    CREATE_JSON="$(curl -fsS -b "$COOKIE_JAR" -X POST "$BASE_URL/api/admin/apps" \
      -H "Content-Type: application/json" \
      -d "{\"name\":\"$NAME\",\"slug\":\"$SLUG\",\"package_name\":\"$PKG\",\"description\":\"DiPlay FYT sideload\"}")"
    APP_ID="$(printf '%s' "$CREATE_JSON" | python3 -c 'import json,sys; print(json.load(sys.stdin)["id"])')"
  fi
else
  echo "[apk-host] using fixed app_id=$APP_ID slug=$SLUG"
fi

echo "[apk-host] upload $APK_PATH (vc=$VC vn=$VN package=$PKG) → app_id=$APP_ID"
UPLOAD_ARGS=(
  -sS -b "$COOKIE_JAR"
  -X POST "$BASE_URL/api/admin/apps/$APP_ID/releases"
  -F "file=@$APK_PATH;type=application/vnd.android.package-archive"
  -F "version_code=$VC"
  -F "version_name=$VN"
  -F "package_name=$PKG"
  -F "published=true"
)
if [[ -n "$CHANGELOG" ]]; then
  UPLOAD_ARGS+=(-F "changelog=$CHANGELOG")
fi

HTTP_CODE="$(curl "${UPLOAD_ARGS[@]}" -o "$RESP_FILE" -w "%{http_code}" || true)"
RESP="$(cat "$RESP_FILE")"

if [[ "$HTTP_CODE" == 2* ]]; then
  echo "[apk-host] OK: $RESP"
elif [[ "$HTTP_CODE" == "409" ]]; then
  echo "[apk-host] already present (versionCode=$VC); continuing: $RESP"
else
  echo "[apk-host] upload failed (HTTP $HTTP_CODE): $RESP" >&2
  exit 1
fi