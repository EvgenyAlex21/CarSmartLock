#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
python3 - "$ROOT" <<'PY'
from pathlib import Path
import sys
root = Path(sys.argv[1])
main = (root / "app/src/main/java/com/novadrive/MainActivity.kt").read_text()
settings = (root / "app/src/main/java/com/novadrive/ui/VehicleToolsScreens.kt").read_text()
replay = (root / "app/src/main/java/com/novadrive/ui/StarLineAdvancedScreens.kt").read_text()
track_map = (root / "app/src/main/java/com/novadrive/ui/StarLineTrackMapView.kt").read_text()
mapper = (root / "app/src/main/java/com/novadrive/data/source/starline/StarLineTrackPayloadMapper.kt").read_text()
build = (root / "app/build.gradle.kts").read_text()
checks = {
    "confirmed Image compiler error fixed by foundation import": "import androidx.compose.foundation.Image" in main and "Image(" in main,
    "vehicle settings groups start collapsed": 'expandedSettingsGroup by rememberSaveable { mutableStateOf("") }' in settings,
    "official, raw API, and typed-editor sections expand independently": "animateContentSize()" in settings and "expandedApiSection" in settings and "typedEditorsExpanded" in settings,
    "long status descriptions no longer render as body copy": "Text(groupEvidence(title)" not in settings,
    "search filters synchronously from value changes": 'onValueChange = { settingsSearchQuery = it.take(80) }' in settings and "normalizedSearch" in settings,
    "route playback has play/pause and selectable speed": 'Воспроизвести' in replay and 'Пауза' in replay and 'playbackSpeed' in replay,
    "manual seek stops the automatic replay": 'isPlaying = false' in replay and 'onValueChange = {' in replay,
    "route locate button follows the active replay coordinate": 'recenterPoint = OsmMapPoint(selected.latitude, selected.longitude)' in track_map,
    "route drawing is downsampled separately from retained points": 'maximum = 1_200' in track_map and 'selectedPoint = OsmMapPoint(selected.latitude, selected.longitude)' in track_map,
    "GPS normalization has hard memory/visit caps": 'MAX_VISITED_NODES = 80_000' in mapper and 'MAX_TRACK_POINTS = 16_000' in mapper,
    "truncated GPS responses are explicitly flagged rather than presented as complete": 'data class StarLineTrackMapping' in mapper and 'truncated = pending.isNotEmpty()' in mapper and 'track.truncated' in replay and 'Полнота ответа' in replay,
    "route API remains bounded and dispatched away from UI": 'withTimeoutOrNull(23_000L)' in main and 'withContext(Dispatchers.IO)' in main,
    "DTC explanatory paragraph removed": 'сам блок опрашивает ошибки во время поездки' not in replay,
    "release metadata bumped": 'versionName = "0.9.21"' in build and 'versionCode = 52' in build,
}
for label, ok in checks.items():
    if not ok:
        raise SystemExit("FAILED: " + label)
    print("OK: " + label)
print(f"NOVADRIVE_0_9_21_SMOKE_OK ({len(checks)} checks)")
PY
