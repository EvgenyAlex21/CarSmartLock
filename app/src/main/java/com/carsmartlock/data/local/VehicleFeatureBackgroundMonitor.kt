package com.carsmartlock.data.local

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.carsmartlock.data.history.StarLineHistoryDiff
import com.carsmartlock.data.history.VehicleHistoryEvent
import com.carsmartlock.data.history.VehicleHistoryStore
import com.carsmartlock.data.model.VehicleIntegrationMode
import com.carsmartlock.data.model.VehicleSource
import com.carsmartlock.data.source.starline.StarLineHttpApiClient
import com.carsmartlock.security.AndroidSecretVault
import java.time.Instant
import java.util.concurrent.TimeUnit

object VehicleFeatureBackgroundMonitor {
    private const val UNIQUE_WORK_NAME = "carsmartlock_vehicle_feature_monitor"
    private const val TELEMETRY_INTERVAL_MINUTES = 30L
    private const val DATE_ONLY_INTERVAL_HOURS = 12L

    fun schedule(
        context: Context,
        reminders: List<VehicleReminder>,
        geofences: List<VehicleGeofence>,
        integrationMode: VehicleIntegrationMode = VehicleIntegrationMode.STARLINE
    ) {
        val activeReminders = reminders.filterNot { it.archived || it.notified }
        val starLineTelemetryEnabled = integrationMode.includes(VehicleSource.STARLINE)
        val needsTelemetry = starLineTelemetryEnabled &&
            (geofences.isNotEmpty() || activeReminders.any { it.metric != ReminderMetric.DATE })
        val hasDateReminders = activeReminders.any { it.metric == ReminderMetric.DATE }
        if (!needsTelemetry && !hasDateReminders) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }

        val interval = if (needsTelemetry) TELEMETRY_INTERVAL_MINUTES else TimeUnit.HOURS.toMinutes(DATE_ONLY_INTERVAL_HOURS)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (needsTelemetry) NetworkType.CONNECTED else NetworkType.NOT_REQUIRED)
            .build()
        val request = PeriodicWorkRequestBuilder<VehicleFeatureMonitorWorker>(interval, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .addTag(UNIQUE_WORK_NAME)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}

class VehicleFeatureMonitorWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        val featureStore = LocalVehicleFeaturesStore(context)
        val historyStore = VehicleHistoryStore(context)

                                                                
        processReminders(featureStore, historyStore, mileageKm = null, motorHours = null)

        // Work may already be running when the user changes modes. Re-read the selected
        // mode before any network operation so TENET-only never polls the StarLine API.
        val integrationMode = VehicleIntegrationModeStore(context).read()
        if (!integrationMode.includes(VehicleSource.STARLINE)) return Result.success()

        val activeReminders = featureStore.reminders().filterNot { it.archived || it.notified }
        val requiresTelemetry = featureStore.geofences().isNotEmpty() || activeReminders.any { it.metric != ReminderMetric.DATE }
        if (!requiresTelemetry) return Result.success()

        return try {
            val api = StarLineHttpApiClient(AndroidSecretVault(context))
            if (!api.restoreSession()) return Result.success()
            val deviceId = api.savedDeviceId()?.takeIf { it.isNotBlank() } ?: return Result.success()
            val state = api.loadState(deviceId, forceFresh = true)

            runCatching {
                val prefs = context.getSharedPreferences("carsmartlock_bg_state_v1", Context.MODE_PRIVATE)
                val prevJson = prefs.getString("last_state_$deviceId", null)
                val previous = prevJson?.let { decodeBgState(it) }
                val diffs = StarLineHistoryDiff.between(previous, state, sourceLabel = "CarSmartLock")
                if (diffs.isNotEmpty()) {
                    historyStore.append(diffs)
                    diffs.forEach { event ->
                        val text = "${event.title} ${event.detail}".lowercase()
                        val category = when {
                            listOf("тревог", "удар", "наклон", "паник", "взлом", "проник").any(text::contains) -> LocalNotificationCategory.ALARM
                            "антиограб" in text && listOf("включ", "актив").any(text::contains) -> LocalNotificationCategory.ANTI_HIJACK_ON
                            "антиограб" in text && listOf("выключ", "снят", "не актив").any(text::contains) -> LocalNotificationCategory.ANTI_HIJACK_OFF
                            "охран" in text && listOf("включ", "постав").any(text::contains) -> LocalNotificationCategory.ARM
                            "охран" in text && listOf("выключ", "снят").any(text::contains) -> LocalNotificationCategory.DISARM
                            ("двигател" in text || "автозапуск" in text) && listOf("работа", "запущ", "актив").any(text::contains) -> LocalNotificationCategory.ENGINE_START
                            ("двигател" in text || "автозапуск" in text) && listOf("не работа", "останов", "выключ", "не актив").any(text::contains) -> LocalNotificationCategory.ENGINE_OFF
                            listOf("двер", "капот", "багаж", "замок", "кузов", "зажиган").any(text::contains) -> LocalNotificationCategory.GENERAL
                            else -> null
                        } ?: return@forEach
                        LocalVehicleNotificationManager.notify(
                            context,
                            featureStore,
                            category,
                            (event.id + event.occurredAtEpochSeconds).hashCode(),
                            event.title,
                            event.detail.ifBlank { event.source }
                        )
                    }
                }
                prefs.edit().putString("last_state_$deviceId", encodeBgState(state)).apply()
            }

            processReminders(featureStore, historyStore, state.mileageKm, state.motorHours)

            val latitude = state.latitude
            val longitude = state.longitude
            val positionAt = state.positionUpdatedAtEpochSeconds
            if (latitude != null && longitude != null && positionAt != null) {
                val transitions = featureStore.evaluateGeofences(latitude, longitude, positionAt)
                transitions.forEach { transition ->
                    val action = if (transition.entered) "Вход" else "Выход"
                    historyStore.append(listOf(VehicleHistoryEvent(
                        id = "geofence-${transition.geofenceId}-${transition.positionAtEpochSeconds}-${transition.entered}",
                        occurredAtEpochSeconds = transition.positionAtEpochSeconds,
                        source = "CarSmartLock · фоновые геозоны",
                        title = "$action: ${transition.geofenceName}",
                        detail = "Переход определён по новой GPS-точке StarLine в фоновом режиме."
                    )))
                    if (transition.shouldNotify) {
                        LocalVehicleNotificationManager.notify(
                            context,
                            featureStore,
                            LocalNotificationCategory.GEOFENCES,
                            (transition.geofenceId + transition.positionAtEpochSeconds).hashCode(),
                            "Геозона CarSmartLock",
                            "$action: ${transition.geofenceName}"
                        )
                    }
                }
            }
            Result.success()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
                                                                                 
                                                                                
            Result.success()
        }
    }

    private fun processReminders(
        store: LocalVehicleFeaturesStore,
        historyStore: VehicleHistoryStore,
        mileageKm: Double?,
        motorHours: Double?
    ) {
        val now = Instant.now().epochSecond
        val active = store.reminders().filterNot { it.archived }
        active.forEach { reminder ->
            val category = if (reminder.metric == ReminderMetric.DATE) {
                LocalNotificationCategory.REMINDERS
            } else {
                LocalNotificationCategory.SMART_REMINDERS
            }
            if (!reminder.notified && !reminder.earlyNotified &&
                !store.isReminderDue(reminder, mileageKm, motorHours) &&
                store.isReminderEarly(reminder, mileageKm, motorHours)
            ) {
                historyStore.append(listOf(VehicleHistoryEvent(
                    id = "local-reminder-early-${reminder.id}",
                    occurredAtEpochSeconds = now,
                    source = "CarSmartLock · фоновые напоминания",
                    title = "Скоро срок: ${reminder.title}",
                    detail = "Досрочное предупреждение для порога ${reminder.target}."
                )))
                val delivered = LocalVehicleNotificationManager.notify(
                    applicationContext, store, category,
                    ("early-${reminder.id}").hashCode(),
                    "Скоро срок обслуживания", reminder.title
                )
                if (!store.notificationEnabled(category) || delivered) store.markReminderEarlyNotified(reminder.id)
            }

            if (!reminder.notified && store.isReminderDue(reminder, mileageKm, motorHours)) {
                val detail = when (reminder.metric) {
                    ReminderMetric.DATE -> "Наступила дата ${reminder.target}."
                    ReminderMetric.MILEAGE -> "Достигнут порог пробега ${reminder.target} км."
                    ReminderMetric.MOTOR_HOURS -> "Достигнут порог моточасов ${reminder.target}."
                }
                historyStore.append(listOf(VehicleHistoryEvent(
                    id = "local-reminder-${reminder.id}",
                    occurredAtEpochSeconds = now,
                    source = "CarSmartLock · фоновые напоминания",
                    title = "Срок напоминания: ${reminder.title}",
                    detail = detail
                )))
                val delivered = LocalVehicleNotificationManager.notify(
                    applicationContext, store, category,
                    reminder.id.hashCode(), "Напоминание автомобиля", reminder.title
                )
                if (!store.notificationEnabled(category) || delivered) store.markReminderNotified(reminder.id)
            }
        }
    }

    private fun encodeBgState(state: com.carsmartlock.data.source.starline.StarLineState): String {
        return listOf(
            state.isArmed, state.alarmTriggered, state.engineRunning, state.ignitionOn,
            state.remoteStartActive, state.anyDoorOpen, state.driverDoorOpen,
            state.frontPassengerDoorOpen, state.rearLeftDoorOpen, state.rearRightDoorOpen,
            state.hoodOpen, state.trunkOpen, state.hijackMode,
            state.systemExtraState?.lowVoltageWarning
        ).joinToString("|") { it?.toString() ?: "null" }
    }

    private fun decodeBgState(raw: String): com.carsmartlock.data.source.starline.StarLineState? {
        val parts = raw.split("|")
        if (parts.size < 14) return null
        fun b(i: Int): Boolean? = when (parts.getOrNull(i)) {
            "true" -> true
            "false" -> false
            else -> null
        }
        return com.carsmartlock.data.source.starline.StarLineState(
            isArmed = b(0),
            alarmTriggered = b(1),
            engineRunning = b(2),
            ignitionOn = b(3),
            remoteStartActive = b(4),
            anyDoorOpen = b(5),
            driverDoorOpen = b(6),
            frontPassengerDoorOpen = b(7),
            rearLeftDoorOpen = b(8),
            rearRightDoorOpen = b(9),
            hoodOpen = b(10),
            trunkOpen = b(11),
            hijackMode = b(12),
            systemExtraState = b(13)?.let {
                com.carsmartlock.data.source.starline.StarLineSystemExtraState(lowVoltageWarning = it)
            },
            isCachedResponse = false
        )
    }

}
