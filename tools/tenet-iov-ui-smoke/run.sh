#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
python3 - "$ROOT/app/src/main/java/com/novadrive/MainActivity.kt" <<'PY'
from pathlib import Path
import sys
s = Path(sys.argv[1]).read_text()
checks = {
    "home status is not falsely connected": 'value = "НЕ ПОДКЛЮЧЁН К NOVADRIVE"' in s,
    "confirmed tiles receive click callbacks": s.count('onClick = { pendingAction =') >= 3,
    "confirmed tile card has click handler": 'Card(\n        onClick = onClick,' in s,
    "catalog card opens feature detail": 'onClick = { selectedFeature = feature }' in s,
    "catalog feature dialog explains disabled send": 'Сейчас команда не отправлена: IOV SDK-сессия NovaDrive отсутствует.' in s,
    "connection requirements dialog is reachable": 'onClick = { showConnectionInfo = true }' in s,
}
for label, ok in checks.items():
    if not ok:
        raise SystemExit(f"FAILED: {label}")
    print(f"OK: {label}")
print("TENET_IOV_UI_INTERACTION_SMOKE_OK")
PY
