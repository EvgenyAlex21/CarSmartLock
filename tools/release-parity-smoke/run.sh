#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
python3 - "$ROOT" <<'PY'
from pathlib import Path
import sys
root=Path(sys.argv[1])
gradle=(root/'app/build.gradle.kts').read_text()
main=(root/'app/src/main/java/com/carsmartlock/MainActivity.kt').read_text()
map1=(root/'app/src/main/java/com/carsmartlock/ui/VehicleMapView.kt').read_text()
map2=(root/'app/src/main/java/com/carsmartlock/ui/StarLineTrackMapView.kt').read_text()
checks={
 'version is 1.0.0 / code 1': 'versionName = "1.0.0"' in gradle and 'versionCode = 1' in gradle,
 'profile does not claim tariffs are view-only': 'Тарифы SIM пока только просматриваются' not in main,
 'profile labels current version': 'Настройки приложения и автомобиля' in main,
 'maps share native OSMdroid tile renderer with app cache and policy-compliant User-Agent': 'OsmTileMapView(' in map1 and 'OsmTileMapView(' in map2 and 'TileSourceFactory.MAPNIK' in (root/'app/src/main/java/com/carsmartlock/ui/OsmTileMapView.kt').read_text() and 'configuration.normalizedUserAgent' in (root/'app/src/main/java/com/carsmartlock/ui/OsmTileMapView.kt').read_text() and 'configuration.userAgentValue = appVersion?.let' in (root/'app/src/main/java/com/carsmartlock/ui/OsmTileMapView.kt').read_text() and 'ACCESS_NETWORK_STATE' in (root/'app/src/main/AndroidManifest.xml').read_text() and 'osmdroidTileCache' in (root/'app/src/main/java/com/carsmartlock/ui/OsmTileMapView.kt').read_text(),
 'Auto tab polls StarLine state in foreground every minute and actively refreshes stale GPS': 'repeatOnLifecycle(Lifecycle.State.RESUMED)' in main and 'AUTO_STATE_REFRESH_INTERVAL_MS = 60_000L' in main and 'AUTO_GPS_STALE_AFTER_SECONDS = 600L' in main and 'AUTO_GPS_REQUEST_INTERVAL_SECONDS = 1_800L' in main and 'starLineApi.sendCommand(deviceId, StarLineCommand.UPDATE_POSITION)' in main and 'STARLINE StarLine' not in main and 'loadState(selected.id, forceFresh = true)' in main,
 'vehicle hero uses the user supplied T7 image, armed-only canopy, sensor markers and engine smoke': 'R.drawable.tenet_t7_user' in (root/'app/src/main/java/com/carsmartlock/ui/TenetT7Visualization.kt').read_text() and 'alarmTriggered' in (root/'app/src/main/java/com/carsmartlock/ui/TenetT7Visualization.kt').read_text() and 'anyDoorOpen' in (root/'app/src/main/java/com/carsmartlock/ui/TenetT7Visualization.kt').read_text() and 'if (canopyVisible && !alarm)' in (root/'app/src/main/java/com/carsmartlock/ui/TenetT7Visualization.kt').read_text() and 'engine_exhaust_smoke' in (root/'app/src/main/java/com/carsmartlock/ui/TenetT7Visualization.kt').read_text() and 'hoodOpen' in (root/'app/src/main/java/com/carsmartlock/ui/TenetT7Visualization.kt').read_text() and 'trunkOpen' in (root/'app/src/main/java/com/carsmartlock/ui/TenetT7Visualization.kt').read_text(),
 'security indicators distinguish armed and disarmed': 'state?.isArmed == true -> Color(0xFF72E6C2)' in main and 'state?.isArmed == false -> Color(0xFFFF6975)' in main and 'state.isArmed == false -> MaterialTheme.colorScheme.error' in main,
 'engine UI uses one StarLine state and blocks only an explicit unsafe start condition': 'resolveEngineRunningState(state, engineRunningConfirmed)' in main and 'val engineRunningForUi = resolvedEngineState == true' in main and '!engineRunningForUi && startBlockReason == null' in main,
 'Smart Comfort write is read-back verified and shown to the user': 'saveSmartComfortOptions(deviceId, options)' in main and 'Настройки переданы в StarLine и подтверждены повторным чтением.' in main and 'put_comfort_options' in (root/'app/src/main/java/com/carsmartlock/data/source/starline/StarLineHttpApiClient.kt').read_text(),
 'Control tab routes Smart Comfort and StarLine controls': 'Text("ОХРАНА"' in main and 'RootTab.CONTROL -> if (profileToolRoute == ProfileToolRoute.SMART_COMFORT)' in main and 'else StarLineControlScreen(' in main,
 'confirmed start and stop are reflected in Auto hero': 'engineStartUiConfirmed = true' in main and 'engineRunningConfirmed = engineStartUiConfirmed' in main and 'snapshot.engineRunning == false && snapshot.remoteStartActive != true -> {' in main and 'engineRunning = resolveEngineRunningState(state, engineRunningConfirmed)' in main,
 'STOP requires StarLine engine-active evidence and a fresh stationary GPS fix': 'val engineActive = state.engineRunning == true || state.remoteStartActive == true' in (root/'app/src/main/java/com/carsmartlock/data/source/starline/StarLineCommandSafety.kt').read_text() and 'currentMovement != false' in (root/'app/src/main/java/com/carsmartlock/data/source/starline/StarLineCommandSafety.kt').read_text(),
 'timed engine start remains explicit alias gated': 'ign_start_nn' in main and 'resolveTimedEngineStart' in (root/'app/src/main/java/com/carsmartlock/data/source/starline/StarLineCommandProtocol.kt').read_text(),
 'local and server push settings are consolidated': 'ProfileToolRoute.NOTIFICATIONS -> NotificationSettingsScreen(' in main and 'ProfileToolRoute.STARLINE_PUSH' not in main,
 'settings presentation catalog exists': (root/'app/src/main/java/com/carsmartlock/data/source/starline/StarLineSettingsPresentation.kt').exists(),
 'new settings unit tests exist': (root/'app/src/test/java/com/carsmartlock/data/source/starline/StarLineSettingsPresentationTest.kt').exists(),
 'GPS track CSV export exists': 'Скопировать GPS-трек в CSV' in (root/'app/src/main/java/com/carsmartlock/ui/StarLineAdvancedScreens.kt').read_text(),
 'SIM tariff screen avoids unsupported API methods and links to official catalogue': 'Каталог тарифов недоступен' in (root/'app/src/main/java/com/carsmartlock/ui/StarLineAdvancedScreens.kt').read_text() and 'https://starline.ru/tariffs/' in (root/'app/src/main/java/com/carsmartlock/ui/StarLineAdvancedScreens.kt').read_text() and 'tariffs/connect' not in (root/'app/src/main/java/com/carsmartlock/data/source/starline/StarLineHttpApiClient.kt').read_text(),
}
for label,ok in checks.items():
 if not ok: raise SystemExit('FAILED: '+label)
 print('OK: '+label)
print('CARSMARTLOCK_0_9_24_RELEASE_PARITY_OK')
PY
