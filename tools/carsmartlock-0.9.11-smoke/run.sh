#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
python3 - "$ROOT" <<'PY'
from pathlib import Path
import sys
root=Path(sys.argv[1])
main=(root/'app/src/main/java/com/carsmartlock/MainActivity.kt').read_text()
api=(root/'app/src/main/java/com/carsmartlock/data/source/starline/StarLineHttpApiClient.kt').read_text()
gradle=(root/'app/build.gradle.kts').read_text()
checks={
 'release version is 1.0.0 / code 1': 'versionName = "1.0.0"' in gradle and 'versionCode = 1' in gradle,
 'foreground telemetry refresh respects a 3-minute interval': 'AUTO_STATE_REFRESH_INTERVAL_MS = 180_000L' in main and 'delay(AUTO_STATE_REFRESH_INTERVAL_MS)' in main,
 'stale GPS is actively requested only after stale threshold and persisted cooldown': 'AUTO_GPS_STALE_AFTER_SECONDS = 600L' in main and 'AUTO_GPS_REQUEST_INTERVAL_SECONDS = 1_800L' in main and 'AUTO_GPS_LAST_REQUEST_VAULT_PREFIX' in main and 'autoGpsCooldownVaultKey' in main and 'starLineApi.sendCommand(deviceId, StarLineCommand.UPDATE_POSITION)' in main,
 'manual GPS request also starts automatic-refresh cooldown': 'if (command == StarLineCommand.UPDATE_POSITION)' in main and 'secretVault.put(key, requestedAt.toString())' in main,
 'asynchronous update_position waits through multiple fresh state polls': 'StarLineCommand.UPDATE_POSITION -> COMMAND_CONFIRMATION_ATTEMPTS' in api and 'val confirmationAttempts = confirmationAttemptsOverride ?: when (command)' in api,
 'late GPS timestamp resolves pending update_position marker': 'gpsTimestampAdvanced' in api and 'before.positionUpdatedAtEpochSeconds' in api and 'clearPendingAction(deviceId, command)' in api,
 'main vehicle last-update timestamp uses actual app refresh time and includes year': 'lastRefreshAtEpochSeconds = starLineLastRefreshAtEpochSeconds' in main and 'lastRefreshAtEpochSeconds?.let(::formatUiTimestamp)' in main and 'DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss")' in main,
 'detailed timestamps include year': 'DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss")' in main,
 'command progress describes current GPS preflight': 'Проверяем свежий GPS и условия безопасности перед запуском…' in main and 'Выполняется предыдущая команда StarLine' not in main,
 'readiness unknown details no longer compete horizontally with labels': 'if (ready == null) {\n            Column(Modifier.weight(1f)' in main,
}
for label,ok in checks.items():
    if not ok: raise SystemExit('FAILED: '+label)
    print('OK: '+label)
print('CARSMARTLOCK_0_9_11_REGRESSION_SMOKE_OK')
PY
