#!/usr/bin/env bash
# Run the golden-frame colour regression suite on an attached device and pull
# any failure diffs into build/golden-out/ for eyeballing.
# Usage: scripts/golden.sh [--record]   (--record overwrites the reference PNGs)
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
require_device
ADB="$(adb_target)"

RECORD_ARG=""
[ "${1:-}" = "--record" ] && RECORD_ARG="-Pandroid.testInstrumentationRunnerArguments.filmshift.golden.record=true" && warn "RECORDING new references"

OUT="build/golden-out"
rm -rf "$OUT"; mkdir -p "$OUT"

log "Instrumented golden-frame tests"
set +e
# leaveApksInstalledAfterRun: the test APK owns DEVICE_DIR below, so the default
# uninstall-after-run deletes the artifacts before we can pull them.
$GRADLE :shared-test:connectedDebugAndroidTest $RECORD_ARG \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true
STATUS=$?
set -e

DEVICE_DIR="/sdcard/Android/media/$APP_ID.golden.test/golden"
if $ADB shell "[ -d $DEVICE_DIR ]" 2>/dev/null; then
  log "Pulling artifacts -> $OUT"
  $ADB pull "$DEVICE_DIR" "$OUT" >/dev/null
  $ADB shell rm -rf "$DEVICE_DIR"
  find "$OUT" -name '*.png' | sed 's/^/  /'
fi

if [ "$RECORD_ARG" != "" ] && [ -d "$OUT" ]; then
  log "Copy accepted references into shared-test/src/androidTest/assets/golden/ before committing"
fi

exit $STATUS
