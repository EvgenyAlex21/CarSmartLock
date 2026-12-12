#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
OUT="${TMPDIR:-/tmp}/novadrive-command-protocol-smoke.jar"
kotlinc \
  "$ROOT/tools/starline-active-command-smoke/Stubs.kt" \
  "$ROOT/app/src/main/java/com/novadrive/data/source/starline/StarLineCommandProtocol.kt" \
  "$ROOT/app/src/main/java/com/novadrive/data/source/starline/StarLineObservedActionCatalog.kt" \
  "$ROOT/tools/command-protocol-smoke/CommandProtocolSmoke.kt" \
  "$ROOT/tools/command-protocol-smoke/ObservedCatalogSmoke.kt" \
  -include-runtime -d "$OUT"
java -cp "$OUT" CommandProtocolSmokeKt
java -cp "$OUT" ObservedCatalogSmokeKt
