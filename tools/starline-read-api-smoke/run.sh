#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
CLIENT="$ROOT/app/src/main/java/com/novadrive/data/source/starline/StarLineHttpApiClient.kt"
CONNECTOR="$ROOT/app/src/main/java/com/novadrive/data/source/starline/StarLineConnector.kt"
ACTIVITY="$ROOT/app/src/main/java/com/novadrive/MainActivity.kt"

for endpoint in \
  '/json/v2/device/${pathSegment(deviceId)}/events' \
  '/json/v3/library/events' \
  '/json/v4/device/${pathSegment(deviceId)}/settings' \
  '/json/v1/device/${pathSegment(deviceId)}/supported_comfort_options'; do
  grep -Fq "$endpoint" "$CLIENT"
done

grep -Fq '.put("period_start", periodStartEpochSeconds)' "$CLIENT"
grep -Fq '.put("period_end", periodEndEpochSeconds)' "$CLIENT"
grep -Fq 'override suspend fun loadEvents' "$CLIENT"
grep -Fq 'override suspend fun loadDeviceSettings' "$CLIENT"
grep -Fq 'override suspend fun loadComfortOptions' "$CLIENT"
grep -Fq 'suspend fun loadEvents' "$CONNECTOR"
grep -Fq 'suspend fun loadDeviceSettings' "$CONNECTOR"
grep -Fq 'suspend fun loadComfortOptions' "$CONNECTOR"

# History/profile are explicitly user-triggered. No remote refresh is inserted
# into the normal telemetry refresh path.
grep -Fq 'onRefreshCloud = { range -> refreshStarLineHistory(range) }' "$ACTIVITY"
grep -Fq 'onRefreshSettings = { starLineDevice?.id?.let(::refreshStarLineDeviceProfile) }' "$ACTIVITY"
grep -Fq 'Text("Загрузить из StarLine"' "$ACTIVITY"
grep -Fq 'Загрузить сведения устройства' "$ACTIVITY"

# Settings mutation endpoints are intentionally not exposed in the UI.
if grep -Eq 'putComfortOptions|updateWebastoSettings|updateRemoteStartSettings|updateShockSensorSettings|updateMonitoringSettings' "$ACTIVITY"; then
  echo 'Unexpected StarLine settings write wired to the UI.' >&2
  exit 1
fi

echo 'STARLINE_READ_API_AND_USER_TRIGGERED_UI_SMOKE_OK'
