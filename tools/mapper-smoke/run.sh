#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
OUT="${TMPDIR:-/tmp}/novadrive-starline-mapper-smoke.jar"
kotlinc \
  "$ROOT/tools/mapper-smoke/stubs/org/json/Json.kt" \
  "$ROOT/app/src/main/java/com/novadrive/data/model/VehicleModels.kt" \
  "$ROOT/app/src/main/java/com/novadrive/data/source/VehicleConnector.kt" \
  "$ROOT/app/src/main/java/com/novadrive/data/source/starline/StarLineConnector.kt" \
  "$ROOT/app/src/main/java/com/novadrive/data/source/starline/StarLinePayloadMapper.kt" \
  "$ROOT/app/src/main/java/com/novadrive/data/source/starline/StarLineTrackPayloadMapper.kt" \
  "$ROOT/app/src/main/java/com/novadrive/data/history/VehicleHistoryEvent.kt" \
  "$ROOT/tools/mapper-smoke/StarLineMapperSmoke.kt" \
  -include-runtime -d "$OUT"
java -jar "$OUT"
