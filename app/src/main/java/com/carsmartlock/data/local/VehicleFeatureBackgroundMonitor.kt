package com.carsmartlock.data.local

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.carsmartlock.data.history.VehicleHistoryEvent
import com.carsmartlock.data.history.VehicleHistoryStore
import com.carsmartlock.data.source.starline.StarLineHttpApiClient
import com.carsmartlock.security.AndroidSecretVault
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Schedules bounded, user-configured background checks for CarSmartLock's local
 * reminders and geofences. It never sends commands to the vehicle.
 *
 * Metric reminders/geofences need a fresh StarLine position/odometer reading;
 * date reminders can be evaluated offline. WorkManager execution is periodic
 * and best-effort, not an exact alarm.
 */
object VehicleFeatureBackgroundMonitor {
    private const val UNIQUE_WORK_NAME = "carsmartlock_vehicle_feature_monitor"
    private const val TELEMETRY_INTERVAL_MINUTES = 30L
    private const val DATE_ONLY_INTERVAL_HOURS = 12L

    fun schedule(context: Context, reminders: List<VehicleReminder>, geofences: List<VehicleGeofence>) {
        val activeReminders = reminders.filterNot { it.archived || it.notified }
        val needsTelemetry = geofences.isNotEmpty() || activeReminders.any { it.metric != ReminderMetric.DATE }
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

        // Date reminders do not depend on network availability.
        processReminders(featureStore, historyStore, mileageKm = null, motorHours = null)

        val activeReminders = featureStore.reminders().filterNot { it.archived || it.notified }
        val requiresTelemetry = featureStore.geofences().isNotEmpty() || activeReminders.any { it.metric != ReminderMetric.DATE }
        if (!requiresTelemetry) return Result.success()

        return try {
            val api = StarLineHttpApiClient(AndroidSecretVault(context))
            if (!api.restoreSession()) return Result.success()
            val deviceId = api.savedDeviceId()?.takeIf { it.isNotBlank() } ?: return Result.success()
            val state = api.loadState(deviceId, forceFresh = true)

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
            // A periodic task will run again on its next interval. No command is
            // replayed and the worker deliberately does not spam notifications.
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
}
