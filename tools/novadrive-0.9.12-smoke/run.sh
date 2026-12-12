#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
python3 - "$ROOT" <<'PYTHON'
from pathlib import Path
import sys
root = Path(sys.argv[1])
main = (root / "app/src/main/java/com/carsmartlock/MainActivity.kt").read_text()
vis = (root / "app/src/main/java/com/carsmartlock/ui/TenetT7Visualization.kt").read_text()
settings = (root / "app/src/main/java/com/carsmartlock/ui/VehicleToolsScreens.kt").read_text()
build = (root / "app/build.gradle.kts").read_text()
control = main[main.index("private fun StarLineControlScreen("):]
order = [
    control.index('Text("ОХРАНА"'),
    control.index('Text("ДВИГАТЕЛЬ"'),
    control.index('Text("БЫСТРЫЕ ДЕЙСТВИЯ"'),
    control.index('Text("УПРАВЛЕНИЕ КЛИМАТОМ"'),
    control.index('Text("РЕЖИМЫ АВТОМОБИЛЯ"'),
    control.index('Text("ВОЗМОЖНОСТИ ЭТОГО StarLine"'),
]
checks = {
    "release version is 0.9.12 / versionCode 43": 'versionCode = 43' in build and 'versionName = "0.9.12"' in build,
    "Control screen is ordered security, engine, quick actions, climate, modes, capabilities": order == sorted(order),
    "obsolete StarLine connection card is absent": 'СВЯЗЬ СО STARLINE' not in control and 'КОМАНДЫ ЭТОГО УСТРОЙСТВА' not in control,
    "climate card is the only settings entry and remains in Control": 'УПРАВЛЕНИЕ КЛИМАТОМ' in control and 'onOpenSmartComfort: () -> Unit' not in settings,
    "Smart Comfort back and Android system back return to Control": 'profileToolReturnTab = RootTab.CONTROL' in main and 'BackHandler(enabled = selectedTab == RootTab.PROFILE && profileToolRoute == ProfileToolRoute.SMART_COMFORT)' in main,
    "successful engine start is reflected immediately on Auto hero": 'engineStartUiConfirmed = true' in main and 'engineRunningConfirmed = engineStartUiConfirmed' in main and 'engineRunning = engineRunningConfirmed || state?.engineRunning == true || state?.remoteStartActive == true' in main,
    "Control engine status uses explicit confirmation and blocks duplicate start": 'val engineRunningForUi = engineRunningConfirmed || state?.engineRunning == true || state?.remoteStartActive == true' in control and '!engineRunningForUi && startBlockReason == null' in control,
    "only timed-start requests create a local countdown": 'engineRuntimeEndsAtEpochSeconds = startedAtEpochSeconds + minutes * 60L' in main and 'No duration was selected; do not invent one.' in main,
    "confirmed stop clears immediate engine visual state": 'engineStartUiConfirmed = false' in main and 'engineRuntimeEndsAtEpochSeconds = null' in main,
    "Smart Comfort options use their own device identifier": 'comfortOptions = starLineComfortDetails.takeIf { starLineComfortDeviceId == starLineDevice?.id }.orEmpty()' in main,
    "UI hero keeps animated engine canopy": 'engineRunning' in vis and 'security_canopy_pulse' in vis and 'ДВИГАТЕЛЬ РАБОТАЕТ' in vis,
}
for label, ok in checks.items():
    if not ok:
        raise SystemExit('FAILED: ' + label)
    print('OK: ' + label)
print('CARSMARTLOCK_0_9_12_CONTROL_AND_ENGINE_UI_SMOKE_OK')
PYTHON
