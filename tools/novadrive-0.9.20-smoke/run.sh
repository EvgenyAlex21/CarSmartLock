#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
python3 - "$ROOT" <<'PYCODE'
from pathlib import Path
import sys
root = Path(sys.argv[1])
main = (root / "app/src/main/java/com/carsmartlock/MainActivity.kt").read_text()
vehicle = (root / "app/src/main/java/com/carsmartlock/ui/VehicleToolsScreens.kt").read_text()
advanced = (root / "app/src/main/java/com/carsmartlock/ui/StarLineAdvancedScreens.kt").read_text()
osm = (root / "app/src/main/java/com/carsmartlock/ui/OsmTileMapView.kt").read_text()
vehicle_map = (root / "app/src/main/java/com/carsmartlock/ui/VehicleMapView.kt").read_text()
track_map = (root / "app/src/main/java/com/carsmartlock/ui/StarLineTrackMapView.kt").read_text()
mapper = (root / "app/src/main/java/com/carsmartlock/data/source/starline/StarLineTrackPayloadMapper.kt").read_text()
build = (root / "app/build.gradle.kts").read_text()
checks = {
    "release is version 0.9.20 / code 51": 'versionName = "0.9.20"' in build and 'versionCode = 51' in build,
    "vehicle map exposes a button that recenters on the current GPS coordinate": 'Icons.Filled.MyLocation' in osm and 'Вернуться к автомобилю' in osm and 'recenterPoint = OsmMapPoint(latitude, longitude)' in vehicle_map,
    "track map keeps the full selected point while drawing a bounded polyline": 'maximum = 1_200' in track_map and 'selectedPoint = OsmMapPoint(selected.latitude, selected.longitude)' in track_map,
    "map overlay geometry is cached and does not rebuild the route on each slider move": 'remember(validPoints)' in osm and 'remember(validPoints) { validPoints.joinToString' in osm and 'if (oldSignature != routeSignature)' in osm,
    "route fetch has IO dispatcher and outer deadline": 'withTimeoutOrNull(23_000L)' in main and 'withContext(Dispatchers.IO)' in main and 'starLineApi.loadTrack(deviceId, begin, end)' in main,
    "GPS payload traversal is iterative and bounded": 'ArrayDeque<Any>' in mapper and 'MAX_VISITED_NODES = 120_000' in mapper and 'MAX_TRACK_POINTS = 30_000' in mapper and 'private fun collect(' not in mapper,
    "route screen caches derived collections and caps stop-list rendering": 'remember(track) { track?.points.orEmpty() }' in advanced and 'stopPoints.take(100)' in advanced and 'Получаем GPS-трек…' in advanced,
    "VIN missing status and data-source explanation are removed": 'VIN пока не получен' not in vehicle and 'ОТКУДА БЕРУТСЯ ДАННЫЕ' not in vehicle,
    "geofence supports editing existing id, center, radius, and notification settings": 'Редактировать геозону' in vehicle and 'editingZone?.copy(' in vehicle and 'Широта центра' in vehicle and 'Уведомлять при входе' in vehicle,
    "reminder metric selector is rendered as three equal selectable buttons": 'НАПОМИНАТЬ ПО' in vehicle and 'ReminderMetric.entries.forEach { option ->' in vehicle and 'RoundedCornerShape(12.dp)' in vehicle and 'metric = option' in vehicle,
    "reminder cards use aligned stacked metadata and equal action buttons": 'Предупредить за ${reminder.earlyThreshold}' in vehicle and 'modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 2.dp' in vehicle and 'statusText' in vehicle,
    "settings screen removes timestamp and manual refresh action": 'Данные от ${formatTimestamp(deviceSettings.fetchedAtEpochSeconds)}' not in vehicle and 'onRefresh: () -> Unit' not in vehicle and 'Обновить' not in vehicle[vehicle.index('fun DeviceSettingsOverviewScreen'):vehicle.index('fun NotificationSettingsScreen')],
    "settings refresh automatically on visible screen at a restrained interval": 'profileToolRoute != ProfileToolRoute.SMART_COMFORT && profileToolRoute != ProfileToolRoute.DEVICE_SETTINGS' in main and 'delay(600_000L)' in main and 'System.currentTimeMillis() / 1000L - fetchedAt < 600L' in main,
    "settings search updates immediately and includes raw API fields": 'rememberSaveable { mutableStateOf("") }' in vehicle and 'onValueChange = { settingsSearchQuery = it.take(80) }' in vehicle and 'matchingApiSettings' in vehicle and 'НАЙДЕННЫЕ ПОЛЯ STARLINE' in vehicle,
    "undocumented tariff endpoint and unused tariff API methods are removed": 'onLoadTariffs' not in advanced and 'tariffCatalog:' not in advanced and 'refreshStarLineSimTariffs' not in main and 'connectStarLineTariff' not in main and 'loadSimTariffs' not in (root / "app/src/main/java/com/carsmartlock/data/source/starline/StarLineHttpApiClient.kt").read_text() and '/tariffs' not in (root / "app/src/main/java/com/carsmartlock/data/source/starline/StarLineHttpApiClient.kt").read_text(),
    "official tariff guide button is centered and uses the requested title": 'Открыть справочник тарифов' in advanced and 'TextAlign.Center' in advanced and 'starline.ru/tariffs/' in advanced,
    "brand image is used by app header and launcher": 'carsmartlock_brand_mark' in main and 'android:icon="@drawable/carsmartlock_brand_mark"' in (root / "app/src/main/AndroidManifest.xml").read_text(),
    "notifications use CarSmartLock monochrome icon": 'ic_notification_carsmartlock' in (root / "app/src/main/java/com/carsmartlock/data/local/LocalVehicleNotificationManager.kt").read_text(),
    "large running-engine countdown is shown on dashboard": 'EngineRuntimeCard(deadlineEpochSeconds' in main and 'До автоматической остановки' in main,
    "SIM and DTC explanatory paragraphs are removed": 'Второй слот SIM2 не подтверждён ответом устройства' not in advanced and 'Основной номер сохраняется в поле tel' not in advanced and 'Как обновляются DTC:' not in advanced,
}
for label, ok in checks.items():
    if not ok:
        raise SystemExit("FAILED: " + label)
    print("OK: " + label)
print(f"CARSMARTLOCK_0_9_20_SMOKE_OK ({len(checks)} checks)")
PYCODE
