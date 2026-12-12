from pathlib import Path
root = Path(__file__).resolve().parents[1]
gradle = (root / "app/build.gradle.kts").read_text()
helper = (root / "app/src/main/java/com/carsmartlock/ui/TransientMessage.kt").read_text()
main = (root / "app/src/main/java/com/carsmartlock/MainActivity.kt").read_text()
advanced = (root / "app/src/main/java/com/carsmartlock/ui/StarLineAdvancedScreens.kt").read_text()
vehicle = (root / "app/src/main/java/com/carsmartlock/ui/VehicleToolsScreens.kt").read_text()
setup = (root / "app/src/main/java/com/carsmartlock/ui/StarLineSetupDialog.kt").read_text()
tenet = (root / "app/src/main/java/com/carsmartlock/ui/TenetAccountSetupDialog.kt").read_text()
checks = {
    "version 0.9.29 / code 60": 'versionName = "0.9.29"' in gradle and "versionCode = 60" in gradle,
    "shared transient feedback helper": "delay(timeoutMillis)" in helper and "LaunchedEffect(message)" in helper,
    "feedback timeout defaults to five seconds": "timeoutMillis: Long = 5_000L" in helper,
    "all root StarLine feedback is timed": all(f"AutoClearTransientMessage({v})" in main for v in ["starLineError", "starLineRefreshMessage", "starLineControlsError", "starLineComfortError", "starLineSettingsError", "starLinePushError", "starLineObdError", "starLineTrackError", "historyCloudError", "securityCommandMessage"]),
    "vehicle profile feedback is timed": "AutoClearTransientMessage(vehicleProfileSaveMessage)" in main,
    "route changes clear stale root feedback": "LaunchedEffect(selectedTab, profileToolRoute)" in main and "vehicleProfileSaveMessage = null" in main,
    "PIN validation feedback is timed": "AutoClearTransientMessage(localError)" in main,
    "route validation and CSV export feedback are timed": "AutoClearTransientMessage(validation)" in advanced and "AutoClearTransientMessage(exportMessage)" in advanced,
    "vehicle form and settings validation are timed": vehicle.count("AutoClearTransientMessage(validation)") >= 3 and "AutoClearTransientMessage(error)" in vehicle,
    "StarLine setup errors are timed": "AutoClearTransientMessage(error)" in setup,
    "TENET account status messages expire after five seconds": "delay(5_000L)" in tenet and "visibleStatusMessage" in tenet,
    "lockout countdown remains separate": "lockoutUntilMillis" in main and "lockoutClock" in main,
}
for label, passed in checks.items(): print(f"{'PASS' if passed else 'FAIL'}  {label}")
if not all(checks.values()): raise SystemExit(1)
print(f"\n{len(checks)}/{len(checks)} checks passed")
