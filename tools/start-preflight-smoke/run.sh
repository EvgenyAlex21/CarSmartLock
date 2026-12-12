#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
OUT="${TMPDIR:-/tmp}/novadrive-start-preflight-smoke.jar"
kotlinc "$ROOT/tools/start-preflight-smoke/Stubs.kt" "$ROOT/app/src/main/java/com/novadrive/data/source/starline/StarLineCommandSafety.kt" "$ROOT/tools/start-preflight-smoke/StartPreflightSmoke.kt" -include-runtime -d "$OUT"
java -jar "$OUT"
