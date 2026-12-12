#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
python3 - "$ROOT" <<'PY'
from pathlib import Path
import sys
root=Path(sys.argv[1])
main=(root/'app/src/main/java/com/carsmartlock/MainActivity.kt').read_text()
api=(root/'app/src/main/java/com/carsmartlock/data/source/starline/StarLineHttpApiClient.kt').read_text()
mapview=(root/'app/src/main/java/com/carsmartlock/ui/OsmTileMapView.kt').read_text()
gradle=(root/'app/build.gradle.kts').read_text()
checks={
 'release version is 1.0.0 / code 1': 'versionName = "1.0.0"' in gradle and 'versionCode = 1' in gradle,
 'stale GPS movement becomes unknown in home UI': 'StarLinePositionFreshness.currentMovement(starLineState' in main and 'Нет свежего GPS-статуса' in main,
 'stale position is fetched before engine and arm commands': 'needsFreshMovement' in api and 'targetArmed &&' in api and api.count('confirmationAttemptsOverride = COMMAND_CONFIRMATION_ATTEMPTS') >= 2 and 'StarLineCommand.UPDATE_POSITION' in api,
 'engine POST requires refreshed position timestamp and resolved movement/speed': 'StarLinePositionFreshness.isFresh(refreshed' in api and 'StarLinePositionFreshness.currentMovement(refreshed' in api and 'positionSpeedRaw' in (root/'app/src/main/java/com/carsmartlock/data/source/starline/StarLinePositionFreshness.kt').read_text(),
 'UI allows API recheck when movement value is unknown and uses normalized result when present': 'requireFreshMovement = movementResolved' in main and 'movementForSafety' in main and 'isMoving = StarLinePositionFreshness.currentMovement' in api,
 'map drag prevents parent LazyColumn gesture interception': 'setOnTouchListener' in mapview and 'requestDisallowInterceptTouchEvent(true)' in mapview and 'requestDisallowInterceptTouchEvent(false)' in mapview,
 'duplicate management banner removed from home': 'ManagementBanner(onClick' not in main and 'Управление автомобилем\\nОхрана и функции StarLine StarLine' not in main,
 'duplicate StarLine subtitle removed from car status heading': 'Данные автомобиля от StarLine' not in main,
 'fresh zero speed overrides conflicting is_move and is tested': 'speedKmh > 0.0' in (root/'app/src/main/java/com/carsmartlock/data/source/starline/StarLinePositionFreshness.kt').read_text() and 'hasMovementFlagSpeedConflict' in main and 'conflictingFlagAtStandstill' in (root/'tools/starline-active-command-smoke/StarLineActiveCommandSmoke.kt').read_text(),
}
for label,ok in checks.items():
 if not ok: raise SystemExit('FAILED: '+label)
 print('OK: '+label)
print('CARSMARTLOCK_0_9_10_REGRESSION_SMOKE_OK')
PY
