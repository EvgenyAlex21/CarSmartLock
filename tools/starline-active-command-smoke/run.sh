#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
OUT="${TMPDIR:-/tmp}/carsmartlock-starline-active-command-smoke.jar"
kotlinc \
  "$ROOT/tools/starline-active-command-smoke/Stubs.kt" \
  "$ROOT/app/src/main/java/com/carsmartlock/data/source/starline/StarLineCommandProtocol.kt" \
  "$ROOT/app/src/main/java/com/carsmartlock/data/source/starline/StarLineCommandSafety.kt" \
  "$ROOT/app/src/main/java/com/carsmartlock/data/source/starline/StarLinePositionFreshness.kt" \
  "$ROOT/tools/starline-active-command-smoke/StarLineActiveCommandSmoke.kt" \
  -include-runtime -d "$OUT"
java -jar "$OUT"
