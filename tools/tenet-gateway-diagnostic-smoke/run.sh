#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
kotlinc \
  "$ROOT/app/src/main/java/com/carsmartlock/data/source/tenet/TenetGatewayDiagnostics.kt" \
  "$ROOT/tools/tenet-gateway-diagnostic-smoke/TenetGatewayDiagnosticSmoke.kt" \
  -include-runtime -d "$OUT/diagnostic-smoke.jar"
java -jar "$OUT/diagnostic-smoke.jar"
