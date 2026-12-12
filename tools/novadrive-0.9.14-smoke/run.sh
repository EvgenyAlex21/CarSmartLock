#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
python3 - "$ROOT" <<'PY'
from pathlib import Path
import sys
root = Path(sys.argv[1])
main = (root / 'app/src/main/java/com/carsmartlock/MainActivity.kt').read_text()
api = (root / 'app/src/main/java/com/carsmartlock/data/source/starline/StarLineHttpApiClient.kt').read_text()
safety = (root / 'app/src/main/java/com/carsmartlock/data/source/starline/StarLineCommandSafety.kt').read_text()
vis = (root / 'app/src/main/java/com/carsmartlock/ui/TenetT7Visualization.kt').read_text()
tools = (root / 'app/src/main/java/com/carsmartlock/ui/VehicleToolsScreens.kt').read_text()
build = (root / 'app/build.gradle.kts').read_text()
control = main[main.index('private fun StarLineControlScreen('):main.index('private fun toFriendlyCommandMessage')]
home = main[main.index('private fun HomeScreen('):main.index('@Composable\nprivate fun VehicleHeroCard')]
comfort = tools[tools.index('fun SmartComfortOverviewScreen('):tools.index('@Composable\nprivate fun StarLineDeviceSettingsEditor')]
checks = {
    'release is version 0.9.14 / code 45': 'versionCode = 45' in build and 'versionName = "0.9.14"' in build,
    'Control order is security, engine, quick actions, climate, vehicle modes': [control.index(x) for x in ['Text("ОХРАНА"', 'Text("ДВИГАТЕЛЬ"', 'Text("БЫСТРЫЕ ДЕЙСТВИЯ"', 'Text("УПРАВЛЕНИЕ КЛИМАТОМ"', 'Text("РЕЖИМЫ АВТОМОБИЛЯ"']] == sorted([control.index(x) for x in ['Text("ОХРАНА"', 'Text("ДВИГАТЕЛЬ"', 'Text("БЫСТРЫЕ ДЕЙСТВИЯ"', 'Text("УПРАВЛЕНИЕ КЛИМАТОМ"', 'Text("РЕЖИМЫ АВТОМОБИЛЯ"']]),
    'StarLine capabilities catalog is removed from Control': 'ВОЗМОЖНОСТИ ЭТОГО StarLine' not in control,
    'obsolete connection card and manual Control refresh are removed': 'СВЯЗЬ СО STARLINE' not in control and 'OutlinedButton(onClick = onRefresh' not in control and 'Text("Обновить")' not in control,
    'latest update is displayed in Security card, after controls': 'Последнее обновление:' in control and control.index('Последнее обновление:') > control.index('Снять тихо'),
    'Auto screen no longer duplicates access/security tiles': 'ДОСТУП И БЕЗОПАСНОСТЬ' not in home and 'StatusCard(' not in home,
    'Auto home retains live animated engine/guard states': 'engineRunningConfirmed = engineStartUiConfirmed' in main and 'ДВИГАТЕЛЬ РАБОТАЕТ' in vis and 'ОХРАНА СНЯТА' in vis and 'ТРЕВОГА' in vis,
    'STOP accepts StarLine-confirmed active engine and requires fresh stationary GPS': 'val engineActive = state.engineRunning == true || state.remoteStartActive == true' in safety and 'currentMovement != false' in safety and 'startedByCarSmartLock' not in safety,
    'STOP remains tappable with active engine and stale GPS so API can request a fresh fix': 'stopCanRefreshGpsBeforeAttempt' in main and 'stopBlockReason == null || stopCanRefreshGpsBeforeAttempt' in main and 'GPS-статус устарел. При остановке автоматически запросим новую точку' in main,
    'STOP rejects an inactive engine before requesting GPS': 'command == StarLineCommand.STOP_ENGINE && before.engineRunning != true && before.remoteStartActive != true' in api,
    'accepted START ownership is promoted only after StarLine reports run/r_start': 'remoteStartRequestKey(deviceId)' in api and 'observeRemoteStartOwnershipFromState' in api and 'state.engineRunning == true || state.remoteStartActive == true' in api,
    'STOP completion also clears local engine state after follow-up reads': 'snapshot.engineRunning == false && snapshot.remoteStartActive != true -> {' in main and 'engineStartUiConfirmed = false' in main and 'engineRuntimeEndsAtEpochSeconds = null' in main,
    'fresh StarLine state is applied after engine command for up to 18 seconds': 'for (attempt in 0 until 12)' in main and 'delay(1_500)' in main,
    'Fuel card toggles percent/litres with 2WD/4WD capacity choices': 'onFuelUnitToggle' in main and 'fuelDisplayInLitres' in main and '2WD · 51 л' in main and '4WD · 57 л' in main,
    'Smart Comfort count is inline and separate settings count is gone': 'Подогревы сидений, руля, стёкол и другие функции автомобиля (${smartComfortOptions.size} шт.)' in control and 'Доступно настроек' not in control,
    'Smart Comfort screen has no manual refresh/reset controls or technical footer': 'Сбросить' not in comfort and 'Обновить' not in comfort and 'CAN-комплектации' not in comfort,
    'Smart Comfort automatically refreshes while visible': 'profileToolRoute != ProfileToolRoute.SMART_COMFORT' in main and 'delay(180_000L)' in main and 'repeatOnLifecycle(Lifecycle.State.RESUMED)' in main,
    'engine success does not use snackbar': 'if (command !in setOf(StarLineCommand.START_ENGINE, StarLineCommand.STOP_ENGINE)) {' in main,
    'motor-hours current value line is absent': 'Текущее значение:' not in control,
    'year is included in visible timestamps': 'dd.MM.yyyy HH:mm:ss' in main,
}
for label, ok in checks.items():
    if not ok:
        raise SystemExit('FAILED: ' + label)
    print('OK: ' + label)
print('CARSMARTLOCK_0_9_14_FEATURE_AND_REGRESSION_SMOKE_OK')
PY
