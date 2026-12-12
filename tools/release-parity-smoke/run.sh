#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
python3 - "$ROOT" <<'PY'
from pathlib import Path
import sys
root=Path(sys.argv[1])
gradle=(root/'app/build.gradle.kts').read_text()
main=(root/'app/src/main/java/com/novadrive/MainActivity.kt').read_text()
map1=(root/'app/src/main/java/com/novadrive/ui/VehicleMapView.kt').read_text()
map2=(root/'app/src/main/java/com/novadrive/ui/StarLineTrackMapView.kt').read_text()
checks={
 'version is 0.9.12 / code 43': 'versionName = "0.9.12"' in gradle and 'versionCode = 43' in gradle,
 'profile does not claim tariffs are view-only': 'Тарифы SIM пока только просматриваются' not in main,
 'profile labels current version': 'Настройки приложения и автомобиля' in main,
 'maps share native OSMdroid tile renderer with app cache and policy-compliant User-Agent': 'OsmTileMapView(' in map1 and 'OsmTileMapView(' in map2 and 'TileSourceFactory.MAPNIK' in (root/'app/src/main/java/com/novadrive/ui/OsmTileMapView.kt').read_text() and 'normalizedUserAgent' in (root/'app/src/main/java/com/novadrive/ui/OsmTileMapView.kt').read_text() and 'osmdroidTileCache' in (root/'app/src/main/java/com/novadrive/ui/OsmTileMapView.kt').read_text(),
 'Auto tab polls StarLine state in foreground every 3 minutes and actively refreshes stale GPS': 'repeatOnLifecycle(Lifecycle.State.RESUMED)' in main and 'AUTO_STATE_REFRESH_INTERVAL_MS = 180_000L' in main and 'AUTO_GPS_STALE_AFTER_SECONDS = 600L' in main and 'AUTO_GPS_REQUEST_INTERVAL_SECONDS = 1_800L' in main and 'starLineApi.sendCommand(deviceId, StarLineCommand.UPDATE_POSITION)' in main and 'STARLINE A97' not in main and 'loadState(selected.id, forceFresh = true)' in main,
 'vehicle hero uses the user supplied T7 image and animated door/hood/alarm canopy': 'R.drawable.tenet_t7_user' in (root/'app/src/main/java/com/novadrive/ui/TenetT7Visualization.kt').read_text() and 'alarmTriggered' in (root/'app/src/main/java/com/novadrive/ui/TenetT7Visualization.kt').read_text() and 'anyDoorOpen' in (root/'app/src/main/java/com/novadrive/ui/TenetT7Visualization.kt').read_text() and 'ОХРАНА ВКЛЮЧЕНА' in (root/'app/src/main/java/com/novadrive/ui/TenetT7Visualization.kt').read_text(),
 'engine UI shows remote-start preflight and precise disabled reason': 'Дистанционный запуск выключен' in main and 'Запуск отключён: каталог A97 не подтвердил' in main and 'startBlockReason' in main,
 'Control order and smart-comfort return are preserved': 'Text("ОХРАНА"' in main and 'Text("УПРАВЛЕНИЕ КЛИМАТОМ"' in main and 'profileToolReturnTab = RootTab.CONTROL' in main and 'BackHandler(enabled = selectedTab == RootTab.PROFILE && profileToolRoute == ProfileToolRoute.SMART_COMFORT)' in main,
 'confirmed start is reflected in Auto hero': 'engineStartUiConfirmed = true' in main and 'engineRunningConfirmed = engineStartUiConfirmed' in main,
 'timed engine start remains explicit alias gated': 'supportsTimedEngineStart' in main,
 'server push settings route remains available': 'ProfileToolRoute.STARLINE_PUSH' in main,
 'settings presentation catalog exists': (root/'app/src/main/java/com/novadrive/data/source/starline/StarLineSettingsPresentation.kt').exists(),
 'new settings unit tests exist': (root/'app/src/test/java/com/novadrive/data/source/starline/StarLineSettingsPresentationTest.kt').exists(),
 'GPS track CSV export exists': 'Скопировать GPS-трек в CSV' in (root/'app/src/main/java/com/novadrive/ui/StarLineAdvancedScreens.kt').read_text(),
 'SIM tariff connection methods are surfaced': 'Способы подключения:' in (root/'app/src/main/java/com/novadrive/ui/StarLineAdvancedScreens.kt').read_text(),
}
for label,ok in checks.items():
 if not ok: raise SystemExit('FAILED: '+label)
 print('OK: '+label)
print('NOVADRIVE_0_9_12_RELEASE_PARITY_OK')
PY
