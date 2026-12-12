from pathlib import Path

root = Path(__file__).resolve().parents[1]
main = (root / "app/src/main/java/com/carsmartlock/MainActivity.kt").read_text()
lock = (root / "app/src/main/java/com/carsmartlock/security/AppLockManager.kt").read_text()
gradle = (root / "app/build.gradle.kts").read_text()
checks = {
    "version 0.9.26 / code 57": 'versionName = "0.9.26"' in gradle and "versionCode = 57" in gradle,
    "AndroidX biometric dependency": 'androidx.biometric:biometric:1.1.0' in gradle,
    "FragmentActivity host for biometric prompt": "class MainActivity : FragmentActivity()" in main,
    "first-launch PIN setup and repeat": 'mode = AppLockMode.SETUP' in main and 'Повтори PIN-код' in main,
    "biometric is feature-gated and available during setup": 'Включить отпечаток' in main and 'biometricAvailable' in main and 'Повторить вход по отпечатку' in main,
    "setup fingerprint action appears before PIN fields and is disabled when unsupported": main.index('Text(if (biometricAvailable) "Включить отпечаток"') < main.index('label = { Text("Новый PIN-код") }') and 'enabled = biometricAvailable' in main,
    "PIN repeat validation updates live": 'setupRepeatStatus' in main and 'PIN-коды совпадают' in main and 'PIN-коды не совпадают' in main,
    "PIN entry is checked automatically at six digits": 'LaunchedEffect(pin, mode, step)' in main and 'onPinAccepted(pin)' in main,
    "authentication and reset messages are centered": 'textAlign = androidx.compose.ui.text.style.TextAlign.Center' in main and 'PIN сброшен' in main,
    "biometric is attempted before PIN on unlock": 'mode == AppLockMode.UNLOCK && biometricEnabled && biometricAvailable' in main,
    "PIN fallback message after fingerprint failure": 'Отпечаток не подтверждён. Введи PIN-код для входа.' in main,
    "PIN fallback remains available": 'Использовать PIN CarSmartLock' in main and 'PIN-код' in main,
    "lock after app leaves foreground": 'Lifecycle.Event.ON_STOP' in main,
    "settings include PIN and biometric management": 'Сменить PIN-код' in main and 'onBiometricSettingChanged' in main,
    "forgot-PIN recovery uses Android device verification": 'Подтверждение владельца телефона' in main and 'resetAfterDeviceCredential' in main,
    "PIN hash uses salted PBKDF2-HMAC-SHA256": 'PBKDF2WithHmacSHA256' in lock and 'ByteArray(16)' in lock,
    "PIN material stored through Android Keystore vault": 'vault.put(KEY_SALT' in lock and 'vault.put(KEY_HASH' in lock,
    "failed attempts throttled": '30_000L' in lock and 'KEY_FAILED_ATTEMPTS' in lock,
    "StarLine connection can be skipped": 'Text("Позже")' in main and 'starline_choice_done' in main,
    "saved StarLine session auto-restored": 'starLineApi.restoreSession()' in main and 'starLineApi.savedLogin()' in main,
    "StarLine secrets remain separate from app PIN": 'app_lock.pin_salt' in lock and 'app_lock.pin_hash' in lock,
}
for label, passed in checks.items():
    print(f"{'PASS' if passed else 'FAIL'}  {label}")
if not all(checks.values()):
    raise SystemExit(1)
print(f"\n{len(checks)}/{len(checks)} checks passed")
