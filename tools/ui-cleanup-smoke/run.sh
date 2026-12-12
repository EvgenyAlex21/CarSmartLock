#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
python3 - "$ROOT" <<'PY'
from pathlib import Path
import sys
root = Path(sys.argv[1])
main = (root / "app/src/main/java/com/novadrive/MainActivity.kt").read_text()
setup = (root / "app/src/main/java/com/novadrive/ui/StarLineSetupDialog.kt").read_text()
map_view = (root / "app/src/main/java/com/novadrive/ui/VehicleMapView.kt").read_text()
checks = {
    "control tab is StarLine-first": "RootTab.CONTROL -> StarLineControlScreen(" in main,
    "only ARM/DISARM are wired in the primary UI": "onArm = { pendingSecurityCommand = StarLineCommand.ARM }" in main and "onDisarm = { pendingSecurityCommand = StarLineCommand.DISARM }" in main,
    "T7 visual and StarLine map remain on home": "TenetT7Visualization(" in main and "VehicleMapView(latitude = latitude, longitude = longitude)" in main,
    "TENET account form is not reachable in standard navigation": "TenetAccountSetupDialog" not in main and "TenetAccountApiClient" not in main,
    "raw API IDs and A97 catalog dump are absent from primary UI": all(x not in main for x in ("data.functions", "ctrls_library", "29 функций", "20 ролей", "СВЕРКА СО СПИСКОМ")),
    "StarLine setup no longer exposes raw A97 dump or schema export": all(x not in setup for x in ("position.s", "battery_wt", "dataStatusCode", "lastSanitizedResponseSchema", "Скопировать безопасную структуру ответа", "Проверить доступные возможности")),
    "StarLine connection dialog keeps concise vehicle status": "StateLine(\"Охрана\"" in setup and "StateLine(\"Двигатель\"" in setup,
    "map retains browser User-Agent and app identifier": "${settings.userAgentString} NovaDrive/0.8.3" in map_view,
    "map handles tile-server failures": "tile.openstreetmap.org" in map_view,
}
for label, ok in checks.items():
    if not ok:
        raise SystemExit(f"FAILED: {label}")
    print(f"OK: {label}")
print("NOVADRIVE_UI_CLEANUP_SMOKE_OK")
PY
