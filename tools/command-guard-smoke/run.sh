#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
OUT="$ROOT/build/check/command-guard-smoke"
mkdir -p "$OUT"
kotlinc \
  "$ROOT/app/src/main/java/com/carsmartlock/data/source/starline/StarLinePendingCommandGuard.kt" \
  "$ROOT/tools/command-guard-smoke/CommandGuardSmoke.kt" \
  -include-runtime -d "$OUT/command-guard-smoke.jar"
java -jar "$OUT/command-guard-smoke.jar"
