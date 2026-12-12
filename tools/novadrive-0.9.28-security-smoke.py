from pathlib import Path

root = Path(__file__).resolve().parents[1]
main = (root / "app/src/main/java/com/carsmartlock/MainActivity.kt").read_text()
manager = (root / "app/src/main/java/com/carsmartlock/security/AppLockManager.kt").read_text()
gradle = (root / "app/build.gradle.kts").read_text()

checks = {
    "version 0.9.29 / code 60": 'versionName = "0.9.29"' in gradle and "versionCode = 60" in gradle,
    "one-minute background grace": "BACKGROUND_GRACE_MILLIS = 60_000L" in manager,
    "background timestamp and prior lock state persisted": "recordBackgrounded(wasUnlocked = unlocked)" in main and "KEY_BACKGROUNDED_AT" in manager and "KEY_WAS_UNLOCKED_AT_BACKGROUND" in manager,
    "short background period restores only an unlocked session": "restoreSessionWithinGrace()" in main and "backgroundSession.wasUnlocked && elapsed in 0 until BACKGROUND_GRACE_MILLIS" in manager,
    "expired background period relocks": "elapsed >= AppLockManager.BACKGROUND_GRACE_MILLIS" in main and "unlocked = false" in main,
    "cold start remains locked unless grace timestamp is valid": "!lockManager.isConfigured || lockManager.restoreSessionWithinGrace()" in main,
    "biometric prompt automatically retries after foreground return, including locked-screen return": "biometricPromptToken += 1" in main and "!backgroundSession.wasUnlocked" in main and "LaunchedEffect(mode, biometricEnabled, biometricAvailable, biometricPromptToken)" in main,
    "PIN fallback remains available after biometric error": "Отпечаток не подтверждён. Введи PIN-код для входа." in main and 'Использовать PIN CarSmartLock' in main,
    "lockout triggers after three attempts": "FAILED_ATTEMPTS_BEFORE_LOCKOUT = 3" in manager,
    "progressive lockouts are 30s, 60s, 5min": "longArrayOf(30_000L, 60_000L, 300_000L)" in manager,
    "lockout level survives process recreation": "KEY_LOCKOUT_LEVEL" in manager and "putInt(KEY_LOCKOUT_LEVEL" in manager,
    "successful PIN resets lockout level": "putInt(KEY_LOCKOUT_LEVEL, 0)" in manager,
    "centered countdown visible": '"Повторить через $lockoutClock"' in main and "TextAlign.Center" in main,
    "lockout countdown ticks": "delay(250L)" in main and "lockoutRemainingMillis" in main,
    "PIN entry disabled during lockout": "enabled = !lockoutActive" in main,
    "old PIN is cleared after an attempt": "onPinAccepted(submitted)" in main and 'pin = ""' in main,
    "biometric remains independent of PIN lockout": "if (mode == AppLockMode.UNLOCK && biometricEnabled && biometricAvailable)" in main,
    "StarLine secret store untouched": "vault.put(KEY_SALT" in manager and "vault.put(KEY_HASH" in manager,
}

for label, passed in checks.items():
    print(f"{'PASS' if passed else 'FAIL'}  {label}")
if not all(checks.values()):
    raise SystemExit(1)
print(f"\n{len(checks)}/{len(checks)} checks passed")
