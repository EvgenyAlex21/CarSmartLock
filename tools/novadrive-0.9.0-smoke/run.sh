#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
BUILD="$ROOT/app/build.gradle.kts"
TRACK="$ROOT/app/src/main/java/com/carsmartlock/data/source/starline/StarLineTrackPayloadMapper.kt"
TRACK_MODEL="$ROOT/app/src/main/java/com/carsmartlock/data/source/starline/StarLineConnector.kt"
CLIENT="$ROOT/app/src/main/java/com/carsmartlock/data/source/starline/StarLineHttpApiClient.kt"
MAIN="$ROOT/app/src/main/java/com/carsmartlock/MainActivity.kt"
UI="$ROOT/app/src/main/java/com/carsmartlock/ui/VehicleToolsScreens.kt"
MAP="$ROOT/app/src/main/java/com/carsmartlock/ui/StarLineTrackMapView.kt"
WORKER="$ROOT/app/src/main/java/com/carsmartlock/data/local/VehicleFeatureBackgroundMonitor.kt"

 grep -Fq 'versionCode = 37' "$BUILD"
 grep -Fq 'versionName = "0.9.6"' "$BUILD"

# Decompiled official StarLine track model is normalized without invented units.
for key in '"t"' '"y"' '"x"' '"s"' '"i"' '"type"' '"waiting_time"'; do
  grep -Fq "$key" "$TRACK"
done
grep -Fq 'speedUnit = when' "$TRACK"
grep -Fq 'waitingTimeRaw' "$TRACK_MODEL"
grep -Fq 'point.nodeType == "STOP"' "$MAP"
grep -Fq 'const stops = $stopsJson' "$MAP"

# Remote-start edits only fields present in server response and validate known ranges.
grep -Fq 'remoteStart.warmUp != null' "$UI"
grep -Fq 'remoteStart.periodStart != null' "$UI"
grep -Fq 'remoteStart.tempStart != null' "$UI"
grep -Fq 'remoteStart.batteryStart != null' "$UI"
grep -Fq 'settings.periodStart == null || value == 0 || value in 2..24' "$CLIENT" || grep -Fq 'value == 0 || value in 2..24' "$CLIENT"
grep -Fq 'value == 0 || value in -27..-3' "$CLIENT"
grep -Fq 'remoteStartMatches(settings, verified)' "$CLIENT"
grep -Fq 'sensorSettingsMatch(settings, verified)' "$CLIENT"
grep -Fq 'option.modifier' "$CLIENT"
grep -Fq 'private suspend fun ensureDeviceWritable' "$CLIENT"
grep -Fq 'connectSimTariff' "$CLIENT"
grep -Fq 'StarLineTariffConnectionState.PENDING' "$MAIN"
grep -Fq 'supported_features' "$CLIENT"
grep -Fq 'settingsWritePath' "$CLIENT"

# Read-before-write and read-after-write for profile, push, settings and comfort.
grep -Fq 'val existing = loadVehicleInfo(deviceId)' "$CLIENT"
grep -Fq 'val verified = loadVehicleInfo(deviceId)' "$CLIENT"
grep -Fq 'val current = loadPushConfig(deviceId)' "$CLIENT"
grep -Fq 'val verified = loadPushConfig(deviceId)' "$CLIENT"
grep -Fq 'val verified = loadSmartComfortOptions(deviceId)' "$CLIENT"
grep -Fq 'requestedName == null || verified.name.orEmpty().trim()' "$CLIENT"

# No write access to shared-device settings.
grep -Fq 'deviceId !in sharedDeviceIds' "$CLIENT"
grep -Fq 'readOnly = starLineDevice?.isShared == true' "$MAIN"
grep -Fq 'enabled = !saving && !readOnly' "$UI"

# WorkManager is periodic best-effort; it only reads state and not commands.
grep -Fq 'enqueueUniquePeriodicWork' "$WORKER"
grep -Fq 'loadState(deviceId, forceFresh = true)' "$WORKER"
if grep -Eq 'sendCommand|executeCommand|setParam|remote_start|ign_start' "$WORKER"; then
  echo 'Background feature monitor must never send vehicle commands.' >&2
  exit 1
fi

# Owner-facing matrix and live test plan are packaged with source.
for file in \
  docs/STARLINE_OFFICIAL_FEATURE_PARITY_0.9.0.md \
  docs/STARLINE_TRACK_SCHEMA_0.9.0.md \
  docs/STARLINE_LIVE_TEST_PLAN_0.9.0.md; do
  test -s "$ROOT/$file"
done

grep -Fq 'resolveTimedEngineStart' "$ROOT/app/src/main/java/com/carsmartlock/data/source/starline/StarLineCommandProtocol.kt"
grep -Fq 'startEngineForMinutes' "$CLIENT"
grep -Fq 'ign_start_nn' "$MAIN"
grep -Fq 'settingsSearchQuery' "$ROOT/app/src/main/java/com/carsmartlock/ui/VehicleToolsScreens.kt"
grep -Fq 'loadObdReport(deviceId, forceRefresh = true)' "$MAIN"
grep -Fq 'опрашивает коды ошибок во время поездки' "$ROOT/app/src/main/java/com/carsmartlock/ui/StarLineAdvancedScreens.kt"
echo 'CARSMARTLOCK_0_9_0_STARLINE_PARITY_SMOKE_OK'
