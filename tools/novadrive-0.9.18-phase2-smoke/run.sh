#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
python3 - "$ROOT" <<'PY'
from pathlib import Path
import sys
root = Path(sys.argv[1])
main = (root / "app/src/main/java/com/carsmartlock/MainActivity.kt").read_text()
api = (root / "app/src/main/java/com/carsmartlock/data/source/starline/StarLineHttpApiClient.kt").read_text()
mapper = (root / "app/src/main/java/com/carsmartlock/data/source/starline/StarLinePayloadMapper.kt").read_text()
profile_ui = (root / "app/src/main/java/com/carsmartlock/ui/VehicleToolsScreens.kt").read_text()
store = (root / "app/src/main/java/com/carsmartlock/data/local/LocalVehicleFeaturesStore.kt").read_text()
history = (root / "app/src/main/java/com/carsmartlock/data/history/VehicleHistoryEvent.kt").read_text()
history_store = (root / "app/src/main/java/com/carsmartlock/data/history/VehicleHistoryStore.kt").read_text()
build = (root / "app/build.gradle.kts").read_text()
control_start = main.index("private fun StarLineControlScreen(")
control_end = main.index("private fun toFriendlyCommandMessage", control_start)
control = main[control_start:control_end]
security_start = main.index("private fun SecurityScreen(")
security_end = main.index("private fun formatUiTimestamp", security_start)
security = main[security_start:security_end]
history_start = main.index("private fun HistoryScreen(")
history_end = main.index("private fun ProfileScreen(", history_start)
history_ui = main[history_start:history_end]
checks = {
    "release is version 0.9.18 / code 49": 'versionCode = 49' in build and 'versionName = "0.9.18"' in build,
    "StarLine response indicator is green on returned snapshot and red on request error": 'ReadinessLine("Ответ блока StarLine", state != null && starLineError.isNullOrBlank()' in control and 'API ответил; отдельное поле online не предусмотрено' not in main,
    "2WD/4WD selector is present in Vehicle Data editor": '"2WD" to "2WD · 51 л"' in profile_ui and '"4WD" to "4WD · 57 л"' in profile_ui and 'Привод и объём топливного бака' in profile_ui,
    "drive layout is persisted locally and fuel capacity maps to 51/57 litres": 'drive_layout' in store and 'if (profile.driveLayout == "4WD") 57 else 51' in main,
    "drive layout saves locally even if StarLine vehicle-info write fails": 'localVehicleProfile = localFeaturesStore.saveVehicleProfile(deviceId, profile)' in main and 'Привод и объём бака сохранены локально в CarSmartLock' in main,
    "Smart Comfort renders under Control tab, not Profile": 'RootTab.CONTROL -> if (profileToolRoute == ProfileToolRoute.SMART_COMFORT)' in main and 'selected = selectedTab == tab' in main and 'onOpenSmartComfort = {' in main and 'selectedTab = RootTab.PROFILE' not in main[main.index('onOpenSmartComfort = {'):main.index('onCommand = {', main.index('onOpenSmartComfort = {'))],
    "Security screen has no manual refresh button or duplicate last-check label": 'Обновить' not in security and 'Последняя проверка' not in security and 'Обновлено:' in security,
    "Security uses real door/hood/trunk/ignition state tiles": all(x in security for x in ('"Двери"', '"Капот"', '"Багажник"', '"Зажигание"', 'state.anyDoorOpen', 'state.hoodOpen', 'state.trunkOpen')),
    "Security distinguishes alarm_state event flags from live state": 'Флаги последних событий' in security and 'не постоянное включённое состояние датчика' in security and 'В последнем отчёте StarLine отмечено' in security,
    "Security shows anti-hijack and shock/tilt bypass plus live configured thresholds": all(x in security for x in ('state.hijackMode', 'state.shockSensorBypassed', 'state.tiltSensorBypassed', 'sensorSettings.shockLight', 'sensorSettings.shockHeavy', 'sensorSettings.tiltSensitivity')),
    "Security auto-loads sensor settings only when opened": 'selectedTab == RootTab.SECURITY && starLineSettingsDeviceId != id' in main and 'refreshStarLineDeviceProfile(id)' in main,
    "History date filters are immediately after title and no manual load/clear controls": history_ui.index('"today" to "Сегодня"') < history_ui.index('"security" to "Охрана"') and 'Загрузить из StarLine' not in history_ui and 'Очистить' not in history_ui and 'onClear' not in history_ui,
    "History cloud events synchronize automatically with one-hour cooldown and seven-day window": 'AUTO_HISTORY_SYNC_INTERVAL_SECONDS = 3_600L' in main and 'AUTO_HISTORY_WINDOW_SECONDS = 7L * 24L * 60L * 60L' in main and 'refreshStarLineHistoryAutomatically(deviceId)' in main and 'starLineApi.loadEvents(' in main,
    "History last-success timestamp persists separately from request attempt": 'AUTO_HISTORY_SYNC_ATTEMPT_VAULT_PREFIX' in main and 'AUTO_HISTORY_SYNC_SUCCESS_VAULT_PREFIX' in main and 'historyCloudLastLoadedAt = Instant.now().epochSecond' in main,
    "Local state transitions are added to event history": 'StarLineHistoryDiff.between(previous, fresh' in main and 'transition("Охрана"' in history and 'transition("Двигатель"' in history and 'sensor("Датчик удара · высокий уровень"' in history,
    "History storage retains up to 1000 unique events": 'const val MAX_EVENTS = 1_000' in history_store and '.distinctBy { it.id }' in history_store,
    "History event cards use muted severity accents": 'val critical = listOf("тревог", "удар", "наклон"' in history_ui and 'accent.copy(alpha = 0.11f)' in history_ui and 'MaterialTheme.colorScheme.tertiary' in history_ui,
    "CALL_DEVICE can be attempted if online field is omitted": 'enabled = !commandBusy && state != null' in control and 'before.isOnline == false && command != StarLineCommand.CALL_DEVICE' in api,
    "motor-hours reset requires stopped engine, stopped car and no active remote start": 'state.remoteStartActive != true' in control and 'before.remoteStartActive == true' in api and 'StarLinePositionFreshness.currentMovement(before, Instant.now().epochSecond) != false' in api,
    "door aggregation respects an individual open flag even if aggregate flag contradicts": 'individualDoorFlags.any { it == true } || aggregateDoorOpen == true' in mapper,
}
for label, ok in checks.items():
    if not ok:
        raise SystemExit('FAILED: ' + label)
    print('OK: ' + label)
print(f'CARSMARTLOCK_0_9_18_PHASE_2_SMOKE_OK ({len(checks)} checks)')
PY
