#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
MAIN="$ROOT/app/src/main/java/com/carsmartlock/MainActivity.kt"
VIS="$ROOT/app/src/main/java/com/carsmartlock/ui/TenetT7Visualization.kt"
MAPPER="$ROOT/app/src/main/java/com/carsmartlock/data/source/starline/StarLineTrackPayloadMapper.kt"
API="$ROOT/app/src/main/java/com/carsmartlock/data/source/starline/StarLineHttpApiClient.kt"
REPLAY="$ROOT/app/src/main/java/com/carsmartlock/ui/StarLineAdvancedScreens.kt"
# The home feed must not reintroduce the old extra status cards or disclaimers.
! grep -q 'HomeComfortStatusCard' "$MAIN"
! grep -q 'EngineRuntimeCard' "$MAIN"
! grep -q 'StarLine не передал подтверждённое время окончания' "$MAIN"
! grep -q 'ДВИГАТЕЛЬ РАБОТАЕТ' "$MAIN"
# Start/Stop controls must live in the security card before the next quick-actions section.
SECURITY_START=$(grep -n 'Text("ОХРАНА"' "$MAIN" | tail -1 | cut -d: -f1)
START_BUTTON=$(grep -n 'Text("Запустить"' "$MAIN" | tail -1 | cut -d: -f1)
STOP_BUTTON=$(grep -n 'Text("Остановить"' "$MAIN" | tail -1 | cut -d: -f1)
QUICK_ACTIONS=$(grep -n 'БЫСТРЫЕ ДЕЙСТВИЯ' "$MAIN" | tail -1 | cut -d: -f1)
test "$SECURITY_START" -lt "$START_BUTTON"
test "$START_BUTTON" -lt "$STOP_BUTTON"
test "$STOP_BUTTON" -lt "$QUICK_ACTIONS"
# Hero gets API/local timer + a positively reported heater flag.
grep -q 'remoteStartTimerRaw' "$MAIN"
grep -q 'heaterActive = heaterActive' "$MAIN"
grep -q 'Icons.Outlined.Thermostat else Icons.Outlined.PowerSettingsNew' "$VIS"
# Official route schema and playback are wired end-to-end.
grep -q 'root.optJSONArray("way")' "$MAPPER"
grep -q 'firstDouble(value, "x", "latitude", "lat")' "$MAPPER"
grep -q 'firstDouble(value, "y", "longitude", "lng", "lon")' "$MAPPER"
grep -q 'firstDouble(data, "mileage")?.div(1_000.0)' "$API"
grep -q 'StarLineTrackMapView(points = points' "$REPLAY"
grep -q 'isPlaying' "$REPLAY"
echo 'CARSMARTLOCK_0_9_23_HOME_CONTROLS_ROUTE_SCHEMA_SMOKE_OK'
