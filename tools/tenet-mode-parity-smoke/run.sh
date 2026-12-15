#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
python3 - "$ROOT" <<'PY'
from pathlib import Path
import sys

root = Path(sys.argv[1])
control = (root / "app/src/main/java/com/carsmartlock/ui/TenetIovControlScreen.kt").read_text(encoding="utf-8")
activity = (root / "app/src/main/java/com/carsmartlock/MainActivity.kt").read_text(encoding="utf-8")

checks = {
    "TENET control flags are resolved from TENET snapshot only":
        "resolveTenetUiVehicleFlags(snapshot, null)" in control,
    "combined mode keeps the TENET control section connected":
        "TenetIovControlSection(" in activity and
        "tenetConnector = tenetConnector.takeIf { integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE }" in activity,
    "combined mode does not remove TENET actions based on StarLine command capabilities":
        "if (command in hiddenBasicCommands)" not in control,
    "TENET engine controls retain start and stop actions":
        "VehicleCommand.START_ENGINE" in control and "VehicleCommand.STOP_ENGINE" in control,
    "TENET access controls retain lock, unlock, arm and disarm actions":
        all(x in control for x in (
            "VehicleCommand.LOCK_DOORS", "VehicleCommand.UNLOCK_DOORS",
            "VehicleCommand.ARM_SECURITY", "VehicleCommand.DISARM_SECURITY"
        )),
    "TENET-only body controls remain part of the shared TENET section":
        all(x in control for x in (
            "OpenWindows", "CloseWindows", "VentilateWindows",
            "UnlockTrunkDoor", "OpenPowerTrunkDoor", "ClosePowerTrunkDoor",
            "OpenSunroof", "CloseSunroof", "TiltSunroof"
        )),
}
failed = []
for label, ok in checks.items():
    print(("OK: " if ok else "FAIL: ") + label)
    if not ok:
        failed.append(label)
if failed:
    raise SystemExit(
        "TENET mode-parity regression detected. The TENET section must expose the same TENET action set "
        "in TENET-only and combined modes; StarLine capability overlap must not hide TENET buttons."
    )
print(f"TENET_MODE_PARITY_SMOKE_OK ({len(checks)} checks)")
PY
