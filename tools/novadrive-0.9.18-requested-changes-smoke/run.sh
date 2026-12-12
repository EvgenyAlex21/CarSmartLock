#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
python3 - "$ROOT" <<'PYCODE'
from pathlib import Path
import sys
root = Path(sys.argv[1])
main = (root / "app/src/main/java/com/carsmartlock/MainActivity.kt").read_text()
setup = (root / "app/src/main/java/com/carsmartlock/ui/StarLineSetupDialog.kt").read_text()
vehicle = (root / "app/src/main/java/com/carsmartlock/ui/VehicleToolsScreens.kt").read_text()
advanced = (root / "app/src/main/java/com/carsmartlock/ui/StarLineAdvancedScreens.kt").read_text()
api = (root / "app/src/main/java/com/carsmartlock/data/source/starline/StarLineHttpApiClient.kt").read_text()
manifest = (root / "app/src/main/AndroidManifest.xml").read_text()
build = (root / "app/build.gradle.kts").read_text()
checks = {
    "version bumped to 0.9.18 / code 49": 'versionName = "0.9.18"' in build and 'versionCode = 49' in build,
    "StarLine connection action is centered": 'horizontalArrangement = Arrangement.Center' in main and 'Управление подключением StarLine' in main,
    "connection dialog no longer contains a vehicle-state card": 'Состояние автомобиля' not in setup and 'Обновить состояние' not in setup,
    "VIN and plate are parsed from account/device snapshots": 'vin = firstString(item, "vin")' in api and 'registrationPlate = firstString(item' in api and 'vin = firstString(data, "vin")' in api,
    "profile automatically persists VIN from StarLine": 'refreshStarLineVehicleInfo' in main and 'cloud?.vin' in main and 'localFeaturesStore.saveVehicleProfile(deviceId, merged)' in main,
    "VIN editor validates and explains manual plate fallback": 'VIN должен содержать 17 символов' in api and 'Государственный номер' in vehicle and 'Бесплатного публичного API РСА/НСИС' in vehicle,
    "route accepts DD.MM.YYYY and calendar selection": 'DateTimeFormatter.ofPattern("dd.MM.uuuu")' in advanced and 'Дата, ДД.ММ.ГГГГ' in advanced and 'DatePickerDialog(' in advanced,
    "route request has a bounded timeout and visible timeout message": 'TRACK_REQUEST_TIMEOUT_SECONDS = 18L' in api and 'timeoutSeconds = TRACK_REQUEST_TIMEOUT_SECONDS' in api and 'не ответил за 18 секунд' in main,
    "motor-hours reset label reflects latest telemetry": 'Сбросить счётчик моточасов (${state?.motorHours' in main and 'String.format(java.util.Locale.US, "%.1f ч", it)' in main,
    "duplicate diagnostics route and screen are removed": 'ProfileToolRoute.DIAGNOSTICS' not in main and 'VehicleDiagnosticsScreen' not in main and 'Диагностика автомобиля' not in main,
    "service/emergency access-code screen and route are removed": 'DeviceAccessCodesScreen' not in main + setup + vehicle + advanced and 'ProfileToolRoute.DEVICE_CODES' not in main and 'Сервисный код' not in main + setup + vehicle + advanced,
    "reminder dates are displayed and accepted as DD.MM.YYYY": 'DateTimeFormatter.ofPattern("dd.MM.uuuu")' in vehicle and 'ДД.ММ.ГГГГ' in vehicle and 'LocalDate.parse(target.trim(), dateFormatter)' in vehicle,
    "reminder editor is a scrollable custom dialog with calendar": 'DialogProperties(usePlatformDefaultWidth = false)' in vehicle and 'rememberScrollState()' in vehicle and 'DatePickerDialog(' in vehicle,
    "local notifications and StarLine push are on one page": 'ProfileToolRoute.NOTIFICATIONS -> NotificationSettingsScreen(' in main and 'onSaveStarLine' in main and 'ЛОКАЛЬНЫЕ УВЕДОМЛЕНИЯ CARSMARTLOCK' in vehicle and 'СОБЫТИЯ ОХРАНЫ' in vehicle,
    "permissions route and first-launch notification prompt exist": 'ProfileToolRoute.PERMISSIONS -> AppPermissionsScreen(' in main and 'notifications_prompted_on_first_launch' in main and 'NotificationManagerCompat.from(appContext).areNotificationsEnabled()' in main,
    "notification permission is declared and system app settings are reachable": 'android.permission.POST_NOTIFICATIONS' in manifest and 'Settings.ACTION_APP_NOTIFICATION_SETTINGS' in main and 'Открыть настройки приложения Android' in vehicle,
    "tariff failure remains associated with selected device and is visible": 'starLineSimTariffsDeviceId = deviceId' in main and 'tariffError = starLineSimTariffsError.takeIf' in main and 'tariffError: String? = null' in advanced,
    "HTTP 500 detail is surfaced without faking a tariff catalog": 'StarLine не смог загрузить каталог тарифов' in api and 'не будет подменять его вымышленным каталогом' in api and 'Открыть официальный справочник тарифов' in advanced,
    "StarLine settings include grouped sections, search and safe typed editor counts": 'Поиск по настройкам' in vehicle and 'СОСТОЯНИЕ НАСТРОЕК' in vehicle and 'поля редактируются' in vehicle and 'РЕДАКТОРЫ ПОДТВЕРЖДЁННЫХ НАСТРОЕК' in vehicle,
    "old standalone push screen is removed": 'StarLinePushNotificationsScreen' not in advanced and 'ProfileToolRoute.STARLINE_PUSH' not in main,
}
for label, ok in checks.items():
    if not ok:
        raise SystemExit("FAILED: " + label)
    print("OK: " + label)
print(f"CARSMARTLOCK_0_9_18_REQUESTED_CHANGES_OK ({len(checks)} checks)")
PYCODE
