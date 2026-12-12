#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
CLIENT="$ROOT/app/src/main/java/com/carsmartlock/data/source/starline/StarLineHttpApiClient.kt"
CONNECTOR="$ROOT/app/src/main/java/com/carsmartlock/data/source/starline/StarLineConnector.kt"
ACTIVITY="$ROOT/app/src/main/java/com/carsmartlock/MainActivity.kt"
ADVANCED="$ROOT/app/src/main/java/com/carsmartlock/ui/StarLineAdvancedScreens.kt"
SETTINGS_UI="$ROOT/app/src/main/java/com/carsmartlock/ui/VehicleToolsScreens.kt"

for endpoint in \
  '/json/v2/device/${pathSegment(deviceId)}/events' \
  '/json/v3/library/events' \
  '/json/v4/device/${pathSegment(deviceId)}/settings' \
  '/json/v1/device/${pathSegment(deviceId)}/supported_comfort_options' \
  '/json/v1/device/${pathSegment(deviceId)}/ways' \
  '/json/v1/device/${pathSegment(deviceId)}/put_comfort_options'; do
  grep -Fq "$endpoint" "$CLIENT"
done

grep -Fq '.put("period_start", periodStartEpochSeconds)' "$CLIENT"
grep -Fq '.put("period_end", periodEndEpochSeconds)' "$CLIENT"
grep -Fq 'override suspend fun loadEvents' "$CLIENT"
grep -Fq 'override suspend fun loadDeviceSettings' "$CLIENT"
grep -Fq 'override suspend fun loadObdReport(deviceId: String, forceRefresh: Boolean)' "$CLIENT"
grep -Fq 'if (!forceRefresh && cached != null' "$CLIENT"
grep -Fq 'OBD_MANUAL_REFRESH_COOLDOWN_SECONDS = 90L' "$CLIENT"
grep -Fq 'lastForcedObdRequestsByDevice[deviceId]' "$CLIENT"
grep -Fq 'loadObdReport(deviceId, forceRefresh = true)' "$ACTIVITY"
grep -Fq 'override suspend fun loadComfortOptions' "$CLIENT"
grep -Fq 'suspend fun loadEvents' "$CONNECTOR"
grep -Fq 'suspend fun loadDeviceSettings' "$CONNECTOR"
grep -Fq 'suspend fun loadComfortOptions' "$CONNECTOR"

# Mutations use pre-read, per-device write guard, constrained schema and read-back.
for function in 'saveVehicleInfo' 'savePushConfig' 'saveRemoteStartSettings' 'saveSensorSettings' 'saveSmartComfortOptions'; do
  grep -Fq "override suspend fun $function" "$CLIENT"
done
grep -Fq 'ensureDeviceWritable(deviceId)' "$CLIENT"
grep -Fq 'val current = loadPushConfig(deviceId)' "$CLIENT"
grep -Fq 'val verified = loadPushConfig(deviceId)' "$CLIENT"
grep -Fq 'remoteStartMatches(settings, verified)' "$CLIENT"
grep -Fq 'sensorSettingsMatch(settings, verified)' "$CLIENT"
grep -Fq 'loadSmartComfortOptions(deviceId)' "$CLIENT"
grep -Fq 'requested.periodStart == null || requested.periodStart == actual.periodStart' "$CLIENT"
grep -Fq 'value == 0 || value in 2..24' "$CLIENT"
grep -Fq 'value == 0 || value in -27..-3' "$CLIENT"
grep -Fq 'timersSpecified' "$CLIENT"
grep -Fq 'private suspend fun ensureDeviceWritable' "$CLIENT"
grep -Fq 'deviceId !in sharedDeviceIds' "$CLIENT"

grep -Fq 'supported_features' "$CLIENT"
grep -Fq 'private fun settingsWritePath' "$CLIENT"
grep -Fq 'if (xmlSettings) "" else "/v3"' "$CLIENT"
# Unsupported tariff API methods are deliberately removed. Do not retry an action
# that the StarLine server reports as unknown; route users to the official guide.
if grep -Fq '/tariffs' "$CLIENT"; then
  echo 'Unexpected undocumented StarLine tariff endpoint in API client' >&2
  exit 1
fi
grep -Fq 'Открыть справочник тарифов' "$ADVANCED"
grep -Fq 'starline.ru/tariffs/' "$ADVANCED"
if grep -Eq 'loadSimTariffs|connectSimTariff|onConnectTariff' "$CONNECTOR" "$CLIENT" "$ADVANCED" "$ACTIVITY"; then
  echo 'Deprecated tariff API operation is still wired into the app' >&2
  exit 1
fi

# Profile/settings screens are wired to these operations and show read-only state for shared devices.
grep -Fq 'onSaveRemoteStart = { config -> starLineDevice?.id?.let { saveStarLineRemoteStartSettings(it, config) } }' "$ACTIVITY"
grep -Fq 'onSaveSensors = { config -> starLineDevice?.id?.let { saveStarLineSensorSettings(it, config) } }' "$ACTIVITY"
grep -Fq 'onSaveStarLine = { config -> starLineDevice?.id?.let { saveStarLinePushConfig(it, config) } }' "$ACTIVITY"
grep -Fq 'readOnly = starLineDevice?.isShared == true' "$ACTIVITY"
grep -Fq 'enabled = !saving && !readOnly && remoteStartDirty' "$SETTINGS_UI"
grep -Fq 'TRACK_REQUEST_TIMEOUT_SECONDS = 18L' "$CLIENT"
grep -Fq 'timeoutSeconds = TRACK_REQUEST_TIMEOUT_SECONDS' "$CLIENT"

echo 'STARLINE_READ_WRITE_SETTINGS_AND_READBACK_NO_UNDOCUMENTED_TARIFF_API_SMOKE_OK'
