#!/usr/bin/env bash
# Shared helpers for the Filmshift dev scripts. Source this, don't run it.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

APP_ID="tech.filmshift.filmshift"
MAIN_ACTIVITY="$APP_ID/.MainActivity"
GRADLE="./gradlew --console=plain"

# Modules that carry commonMain unit tests.
UNIT_TEST_TASKS=":core-model:allTests :core-lut:allTests :shared-test:testDebugUnitTest :render:testDebugUnitTest :composeApp:testDebugUnitTest"

log()  { printf '\033[1;36m==>\033[0m %s\n' "$*"; }
warn() { printf '\033[1;33m!!\033[0m %s\n' "$*" >&2; }
die()  { printf '\033[1;31mxx\033[0m %s\n' "$*" >&2; exit 1; }

adb_bin() {
  if command -v adb >/dev/null 2>&1; then echo adb; return; fi
  local sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
  [ -x "$sdk/platform-tools/adb" ] || die "adb not found. Set ANDROID_HOME."
  echo "$sdk/platform-tools/adb"
}

# Echoes the adb command plus a -s serial when one is selected, so every script
# works with an emulator and a phone attached at the same time.
# Pick a target with:  ANDROID_SERIAL=emulator-5554 scripts/run.sh
adb_target() {
  local adb; adb="$(adb_bin)"
  if [ -n "${ANDROID_SERIAL:-}" ]; then
    echo "$adb -s $ANDROID_SERIAL"
  else
    echo "$adb"
  fi
}

require_device() {
  local adb; adb="$(adb_bin)"
  local serials; serials="$("$adb" devices | tail -n +2 | awk '$2=="device"{print $1}')"
  local n; n="$(echo "$serials" | grep -c . || true)"

  [ "$n" -ge 1 ] || die "No device/emulator attached. Run: $adb devices"

  if [ "$n" -gt 1 ] && [ -z "${ANDROID_SERIAL:-}" ]; then
    warn "$n devices attached:"
    echo "$serials" | sed 's/^/    /' >&2
    die "Set ANDROID_SERIAL to choose one, e.g. ANDROID_SERIAL=$(echo "$serials" | head -1) $0"
  fi

  # Gradle's installDebug honours ANDROID_SERIAL only via this env var.
  [ -n "${ANDROID_SERIAL:-}" ] && export ANDROID_SERIAL
  return 0
}
