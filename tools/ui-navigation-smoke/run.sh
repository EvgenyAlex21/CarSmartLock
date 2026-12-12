#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
python3 - "$ROOT" <<'PYCODE'
from pathlib import Path
import sys
root = Path(sys.argv[1])
main = (root / "app/src/main/java/com/novadrive/MainActivity.kt").read_text()
safety = (root / "app/src/main/java/com/novadrive/data/source/starline/StarLineCommandSafety.kt").read_text()
api = (root / "app/src/main/java/com/novadrive/data/source/starline/StarLineHttpApiClient.kt").read_text()
checks = {
    "notification bell opens event center": "profileToolRoute = ProfileToolRoute.NOTIFICATION_CENTER" in main and "NotificationCenterScreen(" in main,
    "settings gear opens dedicated settings hub": "profileToolRoute = ProfileToolRoute.APP_SETTINGS" in main and "AppSettingsScreen(" in main,
    "settings hub routes to supported feature screens": all(x in main for x in ("ProfileToolRoute.DEVICE_SETTINGS", "ProfileToolRoute.SMART_COMFORT", "ProfileToolRoute.NOTIFICATIONS", "ProfileToolRoute.PERMISSIONS", "ProfileToolRoute.REMINDERS", "ProfileToolRoute.GEOFENCES", "ProfileToolRoute.OBD", "ProfileToolRoute.TRACKS", "ProfileToolRoute.SIM")),
    "push and local notification settings share one route; old route is removed": "ProfileToolRoute.NOTIFICATIONS -> NotificationSettingsScreen(" in main and "ProfileToolRoute.STARLINE_PUSH" not in main,
    "permissions screen is reachable from settings": 'SettingsAction(\"Разрешения\"' in main and "ProfileToolRoute.PERMISSIONS -> AppPermissionsScreen(" in main,
    "notification settings can return to event center": "profileToolParentRoute = ProfileToolRoute.NOTIFICATION_CENTER" in main,
    "missing online flag is tolerated after forced fresh state read": "state.isOnline == false" in safety and "loadState(deviceId, forceFresh = true)" in api,
    "writes block explicit offline but tolerate omitted online field": api.count("if (before.isOnline == false)") >= 2,
    "control UI uses a response indicator, not raw online-field diagnostic text": 'ReadinessLine("Ответ блока A97", state != null && starLineError.isNullOrBlank()' in main and "API ответил; отдельное поле online не предусмотрено" not in main and "state.isOnline != false" in main,
}
for label, ok in checks.items():
    if not ok:
        raise SystemExit("FAILED: " + label)
    print("OK: " + label)
print("NOVADRIVE_UI_NAVIGATION_AND_ONLINE_GUARD_OK")
PYCODE
