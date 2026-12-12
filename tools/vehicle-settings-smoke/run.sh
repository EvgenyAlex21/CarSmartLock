#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
python3 - "$ROOT" <<'PY'
from pathlib import Path
import sys
root = Path(sys.argv[1])
ui = (root / "app/src/main/java/com/novadrive/ui/VehicleToolsScreens.kt").read_text()
main = (root / "app/src/main/java/com/novadrive/MainActivity.kt").read_text()
api = (root / "app/src/main/java/com/novadrive/data/source/starline/StarLineHttpApiClient.kt").read_text()
model = (root / "app/src/main/java/com/novadrive/data/source/starline/StarLineConnector.kt").read_text()
doc = (root / "docs/VEHICLE_SETTINGS_0.9.3.md").read_text()
checks = {
    "official StarLine settings roots are present": all(x in ui for x in (
        '"Основные параметры" to listOf(', '"Запуск двигателя" to listOf(',
        '"Режимы автозапуска" to listOf(', '"Настройка экстренного выключения режима охраны" to emptyList()',
        '"Телематика" to listOf(', '"Настройка датчиков" to listOf(', '"Настройка герконов" to listOf('
    )),
    "search and expandable group interaction are wired": 'expandedSettingsGroup = if (expanded) "" else title' in ui and 'Поиск по настройкам' in ui,
    "entry availability is based on actual returned settings/state": 'fun entryStatus(groupTitle: String, entry: String)' in ui and 'Нет подтверждённых данных' in ui,
    "Smart Comfort is no longer duplicated in the settings overview": 'onOpenSmartComfort: () -> Unit' not in ui and 'Открыть управление комфортом по CAN' not in ui and 'Открыть настройки умного климата' not in ui,
    "Smart Comfort is rendered inside Control and keeps the Control tab selected": 'RootTab.CONTROL -> if (profileToolRoute == ProfileToolRoute.SMART_COMFORT)' in main and 'BackHandler(enabled = selectedTab == RootTab.CONTROL && profileToolRoute == ProfileToolRoute.SMART_COMFORT)' in main and 'onBack = { profileToolRoute = null; profileToolParentRoute = null }' in main and 'profileToolReturnTab' not in main,
    "SIM navigation opens existing SIM screen": 'onOpenSim = { profileToolRoute = ProfileToolRoute.SIM }' in main,
    "remote start and sensor writers remain typed": 'saveRemoteStartSettings' in api and 'saveSensorSettings' in api and 'onSaveSensors' in ui,
    "generic arbitrary JSON write remains absent": 'saveGenericSettings' not in api and 'authenticatedPostJson(settingsWritePath(deviceId, section)' not in api,
    "readback remains in typed writers": 'loadDeviceSettings(deviceId).remoteStartSettings' in api and 'loadDeviceSettings(deviceId).sensorSettings' in api,
    "JSON primitive type is preserved": 'StarLineSettingValueType.NUMBER' in api and 'StarLineSettingValueType.BOOLEAN' in api and 'val type: StarLineSettingValueType' in model,
    "unknown fields remain explicitly read-only": 'нет подтверждённого типизированного способа записи' in (root / "app/src/main/java/com/novadrive/data/source/starline/StarLineSettingsPresentation.kt").read_text(),
    "webasto and monitoring snapshots are separate": 'monitoringSettings = flattenSafeSettings' in api and 'webastoSettings = flattenSafeSettings' in api,
    "settings parser remains bounded and filters secrets": 'depth > 6' in api and 'result.size >= 200' in api and '"password", "passwd", "secret", "token", "pin"' in api,
    "release notes disclose XML SDK boundary": 'XmlSettingsInteractor' in doc and 'observeSettings(deviceId)' in doc and 'saveVariables(deviceId, variables)' in doc and 'read-only' in doc.lower(),
}
for label, ok in checks.items():
    if not ok:
        raise SystemExit('FAILED: ' + label)
    print('OK: ' + label)
print('NOVADRIVE_VEHICLE_SETTINGS_0_9_3_OK')
PY
