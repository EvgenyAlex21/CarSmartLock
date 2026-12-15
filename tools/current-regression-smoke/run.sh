#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
python3 - "$ROOT" <<'PY'
from pathlib import Path
import sys

root = Path(sys.argv[1])
def read(rel: str) -> str:
    path = root / rel
    if not path.is_file():
        raise SystemExit(f"FAILED: required file is missing: {rel}")
    return path.read_text(encoding="utf-8")

main = read("app/src/main/java/com/carsmartlock/MainActivity.kt")
models = read("app/src/main/java/com/carsmartlock/data/model/VehicleModels.kt")
repo = read("app/src/main/java/com/carsmartlock/data/UnifiedVehicleRepository.kt")
tenet_connector = read("app/src/main/java/com/carsmartlock/data/source/tenet/TenetConnector.kt")
tenet_contracts = read("app/src/main/java/com/carsmartlock/data/source/tenet/TenetIovContracts.kt")
tenet_control = read("app/src/main/java/com/carsmartlock/ui/TenetIovControlScreen.kt")
tenet_overview = read("app/src/main/java/com/carsmartlock/ui/TenetVehicleOverviewScreen.kt")
tenet_visual = read("app/src/main/java/com/carsmartlock/ui/TenetT7Visualization.kt")
starline_api = read("app/src/main/java/com/carsmartlock/data/source/starline/StarLineHttpApiClient.kt")
starline_safety = read("app/src/main/java/com/carsmartlock/data/source/starline/StarLineCommandSafety.kt")
background = read("app/src/main/java/com/carsmartlock/data/local/VehicleFeatureBackgroundMonitor.kt")
lock = read("app/src/main/java/com/carsmartlock/security/AppLockManager.kt")
vault = read("app/src/main/java/com/carsmartlock/security/AndroidSecretVault.kt")
manifest = read("app/src/main/AndroidManifest.xml")
gradle = read("app/build.gradle.kts")

checks = {
    "release identity remains version 1.0.0 / code 1 / package com.carsmartlock":
        'versionName = "1.0.0"' in gradle and "versionCode = 1" in gradle and
        'applicationId = "com.carsmartlock"' in gradle,
    "three integration modes remain explicit and source-aware":
        all(x in models for x in ("TENET,", "STARLINE,", "TENET_AND_STARLINE", "fun includes(source: VehicleSource)")),
    "TENET-only home, control and security screens remain wired":
        all(x in main for x in ("TenetVehicleOverviewScreen(", "TenetIovControlScreen(", "TenetIovSecurityScreen(")),
    "history screen filters TENET events separately from StarLine history":
        'event.source.contains("TENET"' in main or 'it.source.contains("TENET"' in main,
    "combined telemetry takes the newest observation per field and retains source metadata":
        "aggregator.newest(tenetSnapshot.engineRunning, starLineSnapshot.engineRunning)" in repo and
        "aggregator.newest(tenetSnapshot.securityArmed, starLineSnapshot.securityArmed)" in repo and
        "aggregator.newest(tenetSnapshot.tires[key], starLineSnapshot.tires[key])" in repo and
        "connections = listOf(tenetResult.connection, starLineResult.connection)" in repo,
    "IOV readiness requires consent, verified account/vehicle, initialized SDK and matching VIN":
        "override val isReady: Boolean" in tenet_connector and
        "userDataConsentGranted && accountAndVehicleVerified" in tenet_connector and
        "sdk?.let { it.isInitialized && hasMatchingVin(it) } == true" in tenet_connector,
    "TENET IOV actions are capability-gated and unresolved commands block unsafe retries":
        "fun supports(action: TenetIovAction)" in tenet_connector and
        "val capabilityConfirmed = supports(action)" in tenet_connector and
        "if (hasUnresolvedCommand)" in tenet_connector and
        "fun supports(action: TenetIovAction): Boolean = false" in tenet_contracts,
    "TENET consent is wired into the main IOV lifecycle":
        "tenetIovDataConsentGranted" in main and "grantTenetIovConsent" in main and
        "if (!tenetIovDataConsentGranted)" in main,
    "TENET metrics remain hidden until an active verified IOV snapshot exists":
        "val telemetryAvailable = iovSessionReady && garageVerified && snapshot != null" in tenet_overview and
        "if (telemetryAvailable)" in tenet_overview and
        "visualSnapshot = displaySnapshot.takeUnless { stale }" in tenet_overview,
    "TENET overview distinguishes missing SDK, inactive IOV and stale telemetry":
        "TenetT7Visualization(" in tenet_overview and
        all(x in tenet_overview for x in (
            "IOV SDK-адаптер не установлен",
            "Штатный канал IOV не активирован",
            "Последние данные старше 5 минут"
        )),
    "TENET vehicle visual covers alarm, security, doors, hood/trunk and engine states":
        all(x in tenet_visual for x in (
            "alarmTriggered", "armed", "driverDoorOpen", "hoodOpen", "trunkOpen", "engineRunning"
        )),
    "TENET body operations and engine commands are capability gated":
        "available = iovReady && connector?.supports(command) == true" in tenet_control and
        "enabled = iovReady && connector?.supports(action.action) == true" in tenet_control and
        all(x in tenet_control for x in (
            "OpenWindows", "CloseWindows", "VentilateWindows", "UnlockTrunkDoor",
            "OpenPowerTrunkDoor", "ClosePowerTrunkDoor", "OpenSunroof", "CloseSunroof", "TiltSunroof"
        )),
    "combined mode keeps the TENET control section wired alongside StarLine":
        "TenetIovControlSection(" in main and
        "tenetConnector = tenetConnector.takeIf { integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE }" in main,
    "StarLine engine safety checks offline state and authoritative engine telemetry":
        "state.isOnline == false" in starline_safety and
        "state.engineRunning == true" in starline_safety and
        "engineActiveFromTelemetry" in starline_safety and
        "engineTelemetryUnknown" in starline_safety and
        "fun startBlockReason" in starline_safety and "fun stopBlockReason" in starline_safety,
    "StarLine API keeps typed writes, device write guard and read-back verification":
        "ensureDeviceWritable(deviceId)" in starline_api and
        "val verified = loadPushConfig(deviceId)" in starline_api and
        all(x in starline_api for x in (
            "saveRemoteStartSettings", "saveSensorSettings", "saveSmartComfortOptions"
        )),
    "background telematics worker is explicitly scoped to StarLine":
        "if (!integrationMode.includes(VehicleSource.STARLINE)) return Result.success()" in background,
    "PIN/app lock and encrypted vault mechanisms remain present":
        "BACKGROUND_GRACE_MILLIS" in lock and "lockoutUntilMillis" in lock and
        "AES/GCM" in vault and "AndroidKeyStore" in vault,
    "network permission required for API and map data is declared":
        "android.permission.INTERNET" in manifest and "android.permission.ACCESS_NETWORK_STATE" in manifest,
}

failed = []
for label, ok in checks.items():
    print(("OK: " if ok else "FAIL: ") + label)
    if not ok:
        failed.append(label)
if failed:
    raise SystemExit(f"{len(failed)} current regression check(s) failed")
print(f"CARSMARTLOCK_CURRENT_REGRESSION_SMOKE_OK ({len(checks)} checks)")
PY
