#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
python3 - "$ROOT" <<'PY'
from pathlib import Path
import sys
root = Path(sys.argv[1])
main = (root / 'app/src/main/java/com/carsmartlock/MainActivity.kt').read_text()
api = (root / 'app/src/main/java/com/carsmartlock/data/source/starline/StarLineHttpApiClient.kt').read_text()
vis = (root / 'app/src/main/java/com/carsmartlock/ui/TenetT7Visualization.kt').read_text()
tools = (root / 'app/src/main/java/com/carsmartlock/ui/VehicleToolsScreens.kt').read_text()
build = (root / 'app/build.gradle.kts').read_text()
control = main[main.index('private fun StarLineControlScreen('):main.index('private fun toFriendlyCommandMessage')]
home = main[main.index('private fun HomeScreen('):main.index('@Composable\nprivate fun VehicleHeroCard')]
comfort = tools[tools.index('fun SmartComfortOverviewScreen('):tools.index('@Composable\nprivate fun StarLineDeviceSettingsEditor')]
checks = {
    'release is version 0.9.16 / code 47': 'versionCode = 47' in build and 'versionName = "0.9.16"' in build,
    'alarm animation draws a cracked canopy': 'if (alarm)' in vis and 'drawPath(' in vis and 'drawCircle(' in vis and 'ТРЕВОГА' in vis,
    'vehicle status is split into security and engine lines': 'ОХРАНА ВКЛЮЧЕНА' in main and 'ДВИГАТЕЛЬ ОСТАНОВЛЕН' in main,
    'home hides periodic polling and GPS policy text': 'Состояние: каждые 3 минуты' not in home and 'не чаще раза в 30 минут' not in home,
    'call action is available when online flag is omitted, but not explicit offline': 'enabled = !commandBusy && state != null && state.isOnline != false' in control and 'CALL_DEVICE -> if (before.isOnline == false)' in api,
    'motor-hours reset retains stationary/off-engine/counter safety gates': 'state.isMoving == false && state.engineRunning == false && state.motorHours != null' in control and 'before.isMoving != false' in api and 'before.engineRunning != false' in api and 'before.motorHours == null' in api,
    'motor-hours reset tolerates omitted online flag but rejects explicit offline': 'before.isOnline == false -> "Сброс моточасов заблокирован' in api,
    'Webasto has an explained dedicated control on Smart Comfort screen': 'Предпусковой подогреватель (Webasto)' in comfort and 'не является подогревом сидений' in comfort and 'onWebastoCommand' in comfort,
    'comfort save action appears after a draft change near the top': 'if (changed)' in comfort and 'Применить изменения' in comfort,
    'smart comfort preserves Control tab highlight': 'if (selectedTab == RootTab.PROFILE && profileToolRoute == ProfileToolRoute.SMART_COMFORT) profileToolReturnTab == tab else selectedTab == tab' in main,
}
for label, ok in checks.items():
    if not ok:
        raise SystemExit('FAILED: ' + label)
    print('OK: ' + label)
print('CARSMARTLOCK_0_9_16_PHASE_1_5_SMOKE_OK')
PY
