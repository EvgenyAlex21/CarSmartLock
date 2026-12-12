#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
OUT="${TMPDIR:-/tmp}/carsmartlock-ui-formatters-smoke.jar"
kotlinc \
  "$ROOT/app/src/main/java/com/carsmartlock/ui/DisplayFormatters.kt" \
  "$ROOT/tools/ui-formatters-smoke/DisplayFormattersSmoke.kt" \
  -include-runtime -d "$OUT"
java -jar "$OUT"
