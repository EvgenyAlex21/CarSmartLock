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
 'version is 0.9.10 / code 41': 'versionName = "0.9.10"' in gradle and 'versionCode = 41' in gradle,
 'profile does not claim tariffs are view-only': 'Тарифы SIM пока только просматриваются' not in main,
 'profile labels current version': 'Настройки приложения и автомобиля' in main,
 'maps share native OSMdroid tile renderer with app cache and policy-compliant User-Agent': 'OsmTileMapView(' in map1 and 'OsmTileMapView(' in map2 and 'TileSourceFactory.MAPNIK' in (root/'app/src/main/java/com/novadrive/ui/OsmTileMapView.kt').read_text() and 'normalizedUserAgent' in (root/'app/src/main/java/com/novadrive/ui/OsmTileMapView.kt').read_text() and 'osmdroidTileCache' in (root/'app/src/main/java/com/novadrive/ui/OsmTileMapView.kt').read_text(),
 'Auto tab polls StarLine state in foreground, starts with forced read, and removes manual refresh': 'repeatOnLifecycle(Lifecycle.State.RESUMED)' in main and 'delay(60_000L)' in main and 'Автообновление каждые 60 секунд' in main and 'STARLINE A97' not in main and 'loadState(selected.id, forceFresh = true)' in main,
 'vehicle hero uses the user supplied T7 image and animated door/hood/alarm canopy': 'R.drawable.tenet_t7_user' in (root/'app/src/main/java/com/novadrive/ui/TenetT7Visualization.kt').read_text() and 'alarmTriggered' in (root/'app/src/main/java/com/novadrive/ui/TenetT7Visualization.kt').read_text() and 'anyDoorOpen' in (root/'app/src/main/java/com/novadrive/ui/TenetT7Visualization.kt').read_text() and 'ОХРАНА ВКЛЮЧЕНА' in (root/'app/src/main/java/com/novadrive/ui/TenetT7Visualization.kt').read_text(),
 'engine UI shows remote-start preflight and precise disabled reason': 'Дистанционный запуск выключен' in main and 'Запуск отключён: каталог A97 не подтвердил' in main and 'startBlockReason' in main,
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
print('NOVADRIVE_0_9_10_RELEASE_PARITY_OK')
PY
