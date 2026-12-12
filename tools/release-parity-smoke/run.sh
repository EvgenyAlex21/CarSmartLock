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
 'version is 0.9.5 / code 36': 'versionName = "0.9.5"' in gradle and 'versionCode = 36' in gradle,
 'profile does not claim tariffs are view-only': 'Тарифы SIM пока только просматриваются' not in main,
 'profile labels current version': 'Версия 0.9.5 · управление через StarLine A97' in main,
 'maps identify current app version': 'NovaDrive/0.9.5' in map1 and 'NovaDrive/0.9.5' in map2,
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
print('NOVADRIVE_0_9_5_RELEASE_PARITY_OK')
PY
