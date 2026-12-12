#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
OUT="$ROOT/build/check/0.7.2"
mkdir -p "$OUT"
kotlinc \
  "$ROOT/app/src/main/java/com/carsmartlock/data/model/VehicleModels.kt" \
  "$ROOT/app/src/main/java/com/carsmartlock/data/source/VehicleConnector.kt" \
  "$ROOT/app/src/main/java/com/carsmartlock/data/source/tenet/TenetIovContracts.kt" \
  "$ROOT/app/src/main/java/com/carsmartlock/data/source/tenet/TenetIovFeatureCatalog.kt" \
  "$ROOT/app/src/main/java/com/carsmartlock/data/source/tenet/TenetConnector.kt" \
  "$ROOT/tools/tenet-iov-smoke/TenetIovSmoke.kt" \
  -include-runtime -d "$OUT/tenet-iov-smoke.jar"
java -jar "$OUT/tenet-iov-smoke.jar"
