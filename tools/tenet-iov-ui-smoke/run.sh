#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
python3 - "$ROOT/app/src/main/java/com/carsmartlock/MainActivity.kt" <<'PY'
from pathlib import Path
import sys
s = Path(sys.argv[1]).read_text()
checks = {
    "TENET IOV remains explicitly deferred in profile": '"TENET IOV"' in s and '"ПОДКЛЮЧЕНИЕ ОТЛОЖЕНО"' in s,
    "account login and garage diagnostics are not exposed in normal UI": 'TenetAccountSetupDialog' not in s and 'TenetAccountApiClient' not in s,
    "control tab is routed to StarLine controls": 'RootTab.CONTROL -> if (profileToolRoute == ProfileToolRoute.SMART_COMFORT)' in s and 'else StarLineControlScreen(' in s,
    "StarLine controls are routed through a single command callback": 'onCommand = { pendingSecurityCommand = it }' in s and 'onCommand: (StarLineCommand) -> Unit' in s,
    "additional StarLine actions are gated by per-device aliases": all(x in s for x in ('ign_start', 'ign_stop', 'arm_start_quiet', 'update_position', 'disarm_trunk', 'getbalance')),
    "security page is a user-facing summary": 'SectionHeader("ОХРАНА STARLINE"' in s and 'data.functions' not in s,
    "raw TENET gateway status is not shown in the normal UI": 'HTTP 503' not in s and 'GET /garage/v1/Cars' not in s,
    "car dashboard uses the T7 visualization": 'TenetT7Visualization(' in s,
    "embedded map is linked to StarLine coordinates": 'VehicleMapView(latitude = latitude, longitude = longitude)' in s,
    "debug command catalog is not rendered in the app shell": 'ctrls_library' not in s and '29 функций' not in s and 'СВЕРКА СО СПИСКОМ' not in s,
}
for label, ok in checks.items():
    if not ok:
        raise SystemExit(f"FAILED: {label}")
    print(f"OK: {label}")
print("CARSMARTLOCK_STARLINE_FIRST_UI_SMOKE_OK")
PY
