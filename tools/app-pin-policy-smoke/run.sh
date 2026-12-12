#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
OUT="${TMPDIR:-/tmp}/carsmartlock-app-pin-policy.jar"
kotlinc "$ROOT/app/src/main/java/com/carsmartlock/security/AppPinPolicy.kt" "$ROOT/tools/app-pin-policy-smoke/AppPinPolicySmoke.kt" -include-runtime -d "$OUT"
java -jar "$OUT"
