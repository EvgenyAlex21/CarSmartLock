#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
python3 - "$ROOT" <<'PY'
from pathlib import Path
import sys
root = Path(sys.argv[1])
main = (root / "app/src/main/java/com/carsmartlock/MainActivity.kt").read_text()
map_view = (root / "app/src/main/java/com/carsmartlock/ui/OsmTileMapView.kt").read_text()
track_map = (root / "app/src/main/java/com/carsmartlock/ui/StarLineTrackMapView.kt").read_text()
comfort_api = (root / "app/src/main/java/com/carsmartlock/data/source/starline/StarLineHttpApiClient.kt").read_text()
comfort_ui = (root / "app/src/main/java/com/carsmartlock/ui/VehicleToolsScreens.kt").read_text()
build = (root / "app/build.gradle.kts").read_text()

control = main[main.index("private fun StarLineControlScreen"): ]
checks = {
    "release metadata is 0.9.24 / 55": 'versionName = "0.9.24"' in build and 'versionCode = 55' in build,
    "ANR-causing zoomToBoundingBox call is removed": "map.zoomToBoundingBox(" not in map_view,
    "route fit uses deferred MapView layout and direct camera math": "map.post {" in map_view and "fitMapToRoute(map, geoPoints, 56)" in map_view and "mercatorY" in map_view,
    "route rendering retains downsampled polyline and selected replay point": "maximum = 1_200" in track_map and "selectedPoint = OsmMapPoint(selected.latitude, selected.longitude)" in track_map,
    "engine buttons are first row, arm/disarm second, quiet third": control.index('Text("Запустить"') < control.index('Text("Поставить"') < control.index('Text("Поставить тихо"'),
    "home receives loaded Smart Comfort options for selected device": "smartComfortOptions = starLineComfortDetails.takeIf { starLineComfortDeviceId == starLineDevice?.id }.orEmpty()" in main and "smartComfortOptions: List<StarLineSmartComfortOption>" in main,
    "heater icon checks Smart Comfort status, auto scenario and selected heaters": all(v in main for v in ['"eng_seat_heater"','"eng_steering_wheel_heater"','"eng_window_mirror_heater"','"eng_climate_cfg_auto"','smartComfortAutoScenarioConfigured','smartComfortStateKnown','smartComfortInferredFromConfiguration']),
    "remote start detection also uses the confirmed timed-start session": "engineRunningConfirmed && engineRuntimeEndsAtEpochSeconds != null" in main,
    "comfort updates remain read-back verified": "put_comfort_options" in comfort_api and "val verified = loadSmartComfortOptions(deviceId)" in comfort_api and "actual.enabled != requested.enabled" in comfort_api,
    "comfort switches reflect API enabled values": "checked = option.enabled" in comfort_ui and "onSave(draft)" in comfort_ui,
}
for label, ok in checks.items():
    if not ok:
        raise SystemExit("FAILED: " + label)
    print("OK: " + label)
print(f"CARSMARTLOCK_0_9_24_SMOKE_OK ({len(checks)} checks)")
PY
