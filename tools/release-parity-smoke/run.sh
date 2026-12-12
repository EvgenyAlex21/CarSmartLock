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
 'version is 0.9.7 / code 38': 'versionName = "0.9.7"' in gradle and 'versionCode = 38' in gradle,
 'profile does not claim tariffs are view-only': 'Тарифы SIM пока только просматриваются' not in main,
 'profile labels current version': 'Настройки приложения и автомобиля' in main,
 'maps share the OSM tile renderer and current app identifier': 'OsmTileMapView(' in map1 and 'OsmTileMapView(' in map2 and 'NovaDrive/0.9.7' in (root/'app/src/main/java/com/novadrive/ui/OsmTileMapView.kt').read_text(),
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
print('NOVADRIVE_0_9_7_RELEASE_PARITY_OK')
PY
