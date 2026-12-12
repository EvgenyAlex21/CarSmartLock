#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
python3 - "$ROOT" <<'PY'
from pathlib import Path
import sys
root = Path(sys.argv[1])
main = (root / "app/src/main/java/com/carsmartlock/MainActivity.kt").read_text()
setup = (root / "app/src/main/java/com/carsmartlock/ui/StarLineSetupDialog.kt").read_text()
map_view = (root / "app/src/main/java/com/carsmartlock/ui/VehicleMapView.kt").read_text()
api = (root / "app/src/main/java/com/carsmartlock/data/source/starline/StarLineHttpApiClient.kt").read_text()
actions = (root / "app/src/main/java/com/carsmartlock/data/source/starline/StarLineObservedActionCatalog.kt").read_text()
checks = {
    "control tab is StarLine-first": "RootTab.CONTROL -> if (profileToolRoute == ProfileToolRoute.SMART_COMFORT)" in main and "else StarLineControlScreen(" in main,
    "StarLine controls use one command callback": "onCommand = { pendingSecurityCommand = it }" in main and "onCommand: (StarLineCommand) -> Unit" in main,
    "additional controls have individual alias gates": all(x in main for x in ("ign_start", "ign_stop", "update_position", "disarm_trunk", "getbalance", "arm_start_quiet")),
    "raw device action catalog is not rendered into the UI": "StarLineObservedActionCatalog.actions.forEach" not in main and "data.functions" not in main and "position.s" not in main,
    "action catalogue and Smart Comfort IDs remain available in data layer": "StarLineObservedActionCatalog" in actions and all(x in api for x in ("eng_seat_heater", "eng_steering_wheel_heater", "eng_window_mirror_heater")),
    "only one embedded vehicle map remains on the dashboard": main.count("VehicleMapView(latitude = latitude, longitude = longitude)") == 1,
    "T7 visual and StarLine map remain on home": "TenetT7Visualization(" in main and "VehicleMapView(latitude = latitude, longitude = longitude)" in main,
    "TENET account form is not reachable in standard navigation": "TenetAccountSetupDialog" not in main and "TenetAccountApiClient" not in main,
    "raw API dumps are absent from UI": all(x not in main for x in ("29 функций", "20 ролей", "СВЕРКА СО СПИСКОМ")),
    "StarLine setup no longer exposes raw StarLine dump or schema export": all(x not in setup for x in ("position.s", "battery_wt", "dataStatusCode", "lastSanitizedResponseSchema", "Скопировать безопасную структуру ответа", "Проверить доступные возможности")),
    "StarLine connection dialog keeps concise vehicle status": "Text(device.name" in setup and "device.model ?: \"StarLine\"" in setup and "· на связи" in setup,
    "map uses shared tile-rendering component": "OsmTileMapView(" in map_view,
    "map uses native OSMdroid tile provider and no WebView blank canvas": "TileSourceFactory.MAPNIK" in (root / "app/src/main/java/com/carsmartlock/ui/OsmTileMapView.kt").read_text() and "android.webkit.WebView" not in (root / "app/src/main/java/com/carsmartlock/ui/OsmTileMapView.kt").read_text(),
}
for label, ok in checks.items():
    if not ok:
        raise SystemExit(f"FAILED: {label}")
    print(f"OK: {label}")
print("CARSMARTLOCK_UI_CLEANUP_SMOKE_OK")
PY
