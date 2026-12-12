from pathlib import Path

root = Path(__file__).resolve().parents[1]
main = (root / "app/src/main/java/com/carsmartlock/MainActivity.kt").read_text()
policy = (root / "app/src/main/java/com/carsmartlock/security/AppPinPolicy.kt").read_text()
manager = (root / "app/src/main/java/com/carsmartlock/security/AppLockManager.kt").read_text()
gradle = (root / "app/build.gradle.kts").read_text()

checks = {
    "version 0.9.29 / code 60": 'versionName = "0.9.29"' in gradle and "versionCode = 60" in gradle,
    "PIN helper captions removed": 'PIN-код: введи 6 цифр' not in main and 'осталось ' not in main and 'Повтори PIN-код из 6 цифр' not in main,
    "setup fields use inline green check / red cross": 'Icons.Outlined.CheckCircle' in main and 'Icons.Outlined.Cancel' in main and 'trailingIcon' in main,
    "PIN validity is validated while typing": 'val firstPinValid = firstPin.length == 6 && AppPinPolicy.isValid(firstPin)' in main and 'val secondPinValid = secondPin.length == 6 && firstPinValid && firstPin == secondPin' in main,
    "save buttons remain disabled until a valid matching pair": 'enabled = firstPinValid && secondPinValid' in main,
    "fingerprint is a separate step after PIN is saved": 'setupPinCreated = true' in main and 'mode = AppLockMode.SETUP_BIOMETRIC' in main and main.index('Text("Сохранить PIN")') < main.index('Text(if (biometricAvailable) "Включить отпечаток"'),
    "fingerprint button cannot be pressed when unavailable": 'enabled = biometricAvailable' in main,
    "PIN/biometric fallback remains available": 'Отпечаток не подтверждён. Введи PIN-код для входа.' in main and 'Использовать PIN CarSmartLock' in main,
    "wrong PIN indicator is cleared for a newly edited code": 'pin == lastSubmittedPin' in main,
    "PIN changed and setup share the same validation": main.count('AppPinPolicy.isValid(firstPin)') >= 1 and 'AppPinPolicy.validationError(firstPin)' in main,
    "secure storage rejects weak PIN even if UI is bypassed": 'require(AppPinPolicy.isValid(pin))' in manager,
    "weak/simple patterns are rejected": 'value.toSet().size == 1' in policy and 'ascending || descending' in policy and 'commonPins' in policy and 'repeat(3)' in policy,
    "forgot PIN reset still requires device credential": 'resetAfterDeviceCredential()' in main and 'Подтверждение владельца телефона' in main,
    "all PIN status text remains centered": 'textAlign = androidx.compose.ui.text.style.TextAlign.Center' in main,
    "PIN storage and hashing are untouched": 'PBKDF2WithHmacSHA256' in manager and 'vault.put(KEY_SALT' in manager and 'vault.put(KEY_HASH' in manager,
}

for label, passed in checks.items():
    print(f"{'PASS' if passed else 'FAIL'}  {label}")
if not all(checks.values()):
    raise SystemExit(1)
print(f"\n{len(checks)}/{len(checks)} checks passed")
