#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
python3 - "$ROOT" <<'PY'
from pathlib import Path
import sys
root=Path(sys.argv[1])
api=(root/'app/src/main/java/com/novadrive/data/source/starline/StarLineHttpApiClient.kt').read_text()
main=(root/'app/src/main/java/com/novadrive/MainActivity.kt').read_text()
comfort=(root/'app/src/main/java/com/novadrive/ui/VehicleToolsScreens.kt').read_text()
mapview=(root/'app/src/main/java/com/novadrive/ui/OsmTileMapView.kt').read_text()
checks={
 'debounce is scoped to device and command': 'lastCommandAttemptsByKey' in api and '"$deviceId:${command.name}"' in api,
 'GPS and SIM confirmation is shortened': 'StarLineCommand.UPDATE_POSITION' in api and ')) 1 else COMMAND_CONFIRMATION_ATTEMPTS' in api,
 'GPS/SIM busy flag does not disable engine actions': 'quickTelemetryCommandBusy' in main and 'quickTelemetryBusy = quickTelemetryCommandBusy' in main and 'enabled = !commandBusy && !controlsLoading && device?.isShared != true && state != null && startAvailable' in main,
 'Smart Comfort read-before-write sends only changed entries': 'val changed = options.filter' in api and 'changed.forEach { option ->' in api,
 'Smart Comfort read-back checks changed options': 'val mismatches = changed.filter' in api,
 'heater labels are localized': all(x in api for x in ('eng_seat_heater','eng_seat_cooler','eng_steering_wheel_heater','eng_window_mirror_heater')),
 'comfort editor supports all API-returned options': 'items(draft, key = { it.id })' in comfort,
 'control page opens Smart Comfort settings': 'onOpenSmartComfort' in main and 'Подогревы и климат' in main,
 'OSM map renders raster tiles without external Leaflet CDN': 'TileSourceFactory.MAPNIK' in mapview and 'org.osmdroid.views.MapView' in mapview and 'onRelease' in mapview and 'Configuration.getInstance()' in mapview,
 'OSMdroid map uses a versioned app User-Agent': 'configuration.userAgentValue = configuration.normalizedUserAgent' in mapview and 'osmdroidBasePath = cacheRoot' in mapview and 'osmdroidTileCache = tileCache' in mapview,
 'anti-hijack does not use a bare toggle': '"hijack" -> false' in main,
 'safe preflight null does not fall through to a blocking Elvis default': 'val startBlockReason = state?.let(StarLineCommandSafety::startBlockReason)' in main and 'val stopBlockReason = state?.let(StarLineCommandSafety::stopBlockReason)' in main and '?: "Сначала обнови состояние автомобиля."' not in main,
}
for label,ok in checks.items():
 if not ok: raise SystemExit('FAILED: '+label)
 print('OK: '+label)
print('NOVADRIVE_0_9_8_REGRESSION_SMOKE_OK')
PY
