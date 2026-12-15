package com.carsmartlock.data.local

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import java.security.MessageDigest
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

                                                                                      
enum class ReminderMetric { DATE, MILEAGE, MOTOR_HOURS }

/** Привод хранится в универсальном формате; значения 2WD/4WD из старых профилей мигрируют. */
fun normalizeDriveLayout(value: String?): String = when (value?.trim()?.uppercase()) {
    "2WD", "FWD", "FRONT", "FRONT_WHEEL", "ПЕРЕДНИЙ" -> "FWD"
    "RWD", "REAR", "REAR_WHEEL", "ЗАДНИЙ" -> "RWD"
    "4WD", "AWD", "ALL_WHEEL", "FULL", "ПОЛНЫЙ" -> "AWD"
    else -> "FWD"
}

data class VehicleReminder(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val comment: String = "",
    val metric: ReminderMetric,
    val target: String,
    val notified: Boolean = false,
    val createdAtEpochSeconds: Long = System.currentTimeMillis() / 1000L,
                                                                               
    val earlyThreshold: String = "",
    val earlyNotified: Boolean = false,
    val archived: Boolean = false
)

data class LocalVehicleProfile(
    val vehicleName: String = "",
    val registrationPlate: String = "",
    val vin: String = "",
    val category: String = "Легковой",
                                                                                            
    val driveLayout: String = "FWD",
    /** "" — авто, "tenet" — фото TENET, иначе ключ типа кузова (sedan, crossover, ...). */
    val bodyType: String = "",
    /** Объём бака, л. 0 — не задан (для TENET берётся по приводу, для остальных литры не показываются). */
    val fuelTankLitres: Int = 0
)

data class VehicleGeofence(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int,
    val notifyOnEntry: Boolean = true,
    val notifyOnExit: Boolean = true,
                                                                                               
    val lastInside: Boolean? = null,
    val lastEvaluatedPositionAtEpochSeconds: Long? = null
)

enum class LocalNotificationCategory(val key: String, val title: String) {
    ALARM("alarm", "Тревога"),
    ANTI_HIJACK_OFF("anti_hijack_off", "Выключение режима антиограбления"),
    ANTI_HIJACK_ON("anti_hijack_on", "Включение режима антиограбления"),
    DISARM("disarm", "Снятие с охраны"),
    ARM("arm", "Постановка на охрану"),
    LOW_BALANCE("low_balance", "Необходимо пополнить счёт"),
    GENERAL("general", "Общие уведомления"),
    ENGINE_OFF("engine_off", "Выключение двигателя"),
    ENGINE_START("engine_start", "Запуск двигателя"),
    AUX_OFF("aux_off", "Выключение дополнительного канала"),
    AUX_ON("aux_on", "Включение дополнительного канала"),
    SMART_REMINDERS("smart_reminders", "Умные напоминания"),
    COMMUNICATION("communication", "Контроль канала связи"),
    PARKING("parking", "Оплата парковки"),
    REMINDERS("reminders", "Напоминания CarSmartLock"),
    GEOFENCES("geofences", "Геозоны CarSmartLock"),
    REED("reed", "Контроль датчиков / герконов")
}

   
                                                                                 
                                                                              
   
class LocalVehicleFeaturesStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    @Synchronized
    fun reminders(): List<VehicleReminder> = readArray(KEY_REMINDERS).mapNotNull { item ->
        runCatching {
            VehicleReminder(
                id = item.getString("id"),
                title = item.getString("title"),
                comment = item.optString("comment", ""),
                metric = ReminderMetric.valueOf(item.getString("metric")),
                target = item.getString("target"),
                notified = item.optBoolean("notified", false),
                createdAtEpochSeconds = item.optLong("created", 0L),
                earlyThreshold = item.optString("early_threshold", ""),
                earlyNotified = item.optBoolean("early_notified", false),
                archived = item.optBoolean("archived", false)
            )
        }.getOrNull()
    }

    @Synchronized
    fun saveReminder(reminder: VehicleReminder): List<VehicleReminder> {
        val all = (reminders().filterNot { it.id == reminder.id } + reminder)
            .sortedBy { it.createdAtEpochSeconds }
        persistReminders(all)
        return all
    }

    @Synchronized
    fun markReminderNotified(id: String): List<VehicleReminder> {
        val updated = reminders().map { if (it.id == id) it.copy(notified = true) else it }
        persistReminders(updated)
        return updated
    }

    @Synchronized
    fun markReminderEarlyNotified(id: String): List<VehicleReminder> {
        val updated = reminders().map { if (it.id == id) it.copy(earlyNotified = true) else it }
        persistReminders(updated)
        return updated
    }

    @Synchronized
    fun archiveReminder(id: String, archived: Boolean = true): List<VehicleReminder> {
        val updated = reminders().map { if (it.id == id) it.copy(archived = archived) else it }
        persistReminders(updated)
        return updated
    }

    @Synchronized
    fun deleteReminder(id: String): List<VehicleReminder> {
        val updated = reminders().filterNot { it.id == id }
        persistReminders(updated)
        return updated
    }

    private fun persistReminders(items: List<VehicleReminder>) {
        writeArray(KEY_REMINDERS, JSONArray().apply {
            items.forEach { item ->
                put(JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("comment", item.comment)
                    .put("metric", item.metric.name)
                    .put("target", item.target)
                    .put("notified", item.notified)
                    .put("created", item.createdAtEpochSeconds)
                    .put("early_threshold", item.earlyThreshold)
                    .put("early_notified", item.earlyNotified)
                    .put("archived", item.archived))
            }
        })
    }

    @Synchronized
    fun vehicleProfile(deviceId: String?): LocalVehicleProfile? {
        if (deviceId.isNullOrBlank()) return null
        val raw = prefs.getString(profileKey(deviceId), null) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            LocalVehicleProfile(
                vehicleName = json.optString("vehicle_name", ""),
                registrationPlate = json.optString("registration_plate", ""),
                vin = json.optString("vin", ""),
                category = json.optString("category", "Легковой"),
                driveLayout = normalizeDriveLayout(json.optString("drive_layout", "FWD")),
                bodyType = json.optString("body_type", "").trim().lowercase(),
                fuelTankLitres = json.optInt("fuel_tank_litres", 0).coerceIn(0, 300)
            )
        }.getOrNull()
    }

    @Synchronized
    fun saveVehicleProfile(deviceId: String?, profile: LocalVehicleProfile): LocalVehicleProfile {
        require(!deviceId.isNullOrBlank()) { "Сначала выбери устройство StarLine." }
        val normalized = profile.copy(
            vehicleName = profile.vehicleName.trim(),
            registrationPlate = profile.registrationPlate.trim().uppercase(),
            vin = profile.vin.trim().uppercase(),
            driveLayout = normalizeDriveLayout(profile.driveLayout),
            bodyType = profile.bodyType.trim().lowercase(),
            fuelTankLitres = profile.fuelTankLitres.coerceIn(0, 300)
        )
        if (normalized.vin.isNotEmpty()) require(normalized.vin.length == 17 && normalized.vin.all { it in 'A'..'Z' || it in '0'..'9' } && normalized.vin.none { it in "IOQ" }) {
            "VIN должен содержать 17 символов и не включать I, O или Q."
        }
        prefs.edit().putString(profileKey(deviceId), JSONObject()
            .put("vehicle_name", normalized.vehicleName)
            .put("registration_plate", normalized.registrationPlate)
            .put("vin", normalized.vin)
            .put("category", normalized.category)
            .put("drive_layout", normalized.driveLayout)
            .put("body_type", normalized.bodyType)
            .put("fuel_tank_litres", normalized.fuelTankLitres)
            .toString()).apply()
        return normalized
    }

    /** Цвет кузова TENET (общий для приложения, не привязан к устройству StarLine). "" — фото по умолчанию. */
    @Synchronized
    fun tenetPaintColor(): String = prefs.getString("tenet_paint_color", "black").orEmpty().ifBlank { "black" }

    @Synchronized
    fun saveTenetPaintColor(colorId: String) {
        prefs.edit().putString("tenet_paint_color", colorId.trim().lowercase().ifBlank { "black" }).apply()
    }

    private fun profileKey(deviceId: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(deviceId.toByteArray(Charsets.UTF_8))
        val suffix = digest.take(12).joinToString("") { "%02x".format(it) }
        return "vehicle_profile_$suffix"
    }
    @Synchronized
    fun geofences(): List<VehicleGeofence> = readArray(KEY_GEOFENCES).mapNotNull { item ->
        runCatching {
            VehicleGeofence(
                id = item.getString("id"),
                name = item.getString("name"),
                latitude = item.getDouble("lat"),
                longitude = item.getDouble("lon"),
                radiusMeters = item.getInt("radius"),
                notifyOnEntry = item.optBoolean("entry", true),
                notifyOnExit = item.optBoolean("exit", true),
                lastInside = if (item.isNull("inside")) null else item.optBoolean("inside"),
                lastEvaluatedPositionAtEpochSeconds = item.optLong("position_ts").takeIf { it > 0L }
            )
        }.getOrNull()
    }

    @Synchronized
    fun saveGeofence(geofence: VehicleGeofence): List<VehicleGeofence> {
        require(geofence.radiusMeters in 50..5000) { "Радиус геозоны должен быть от 50 до 5000 м." }
        val all = (geofences().filterNot { it.id == geofence.id } + geofence).take(3)
        persistGeofences(all)
        return all
    }

    @Synchronized
    fun deleteGeofence(id: String): List<VehicleGeofence> {
        val all = geofences().filterNot { it.id == id }
        persistGeofences(all)
        return all
    }

       
                                                                               
                                                                          
       
    @Synchronized
    fun evaluateGeofences(latitude: Double, longitude: Double, positionAtEpochSeconds: Long): List<GeofenceTransition> {
        if (!latitude.isFinite() || !longitude.isFinite() || positionAtEpochSeconds <= 0L) return emptyList()
        val transitions = mutableListOf<GeofenceTransition>()
        val updated = geofences().map { zone ->
            if (zone.lastEvaluatedPositionAtEpochSeconds != null && positionAtEpochSeconds <= zone.lastEvaluatedPositionAtEpochSeconds) {
                zone
            } else {
                val inside = distanceMeters(latitude, longitude, zone.latitude, zone.longitude) <= zone.radiusMeters
                val before = zone.lastInside
                if (before != null && before != inside) {
                    val entered = inside
                    transitions += GeofenceTransition(
                        geofenceId = zone.id,
                        geofenceName = zone.name,
                        entered = entered,
                        shouldNotify = if (entered) zone.notifyOnEntry else zone.notifyOnExit,
                        positionAtEpochSeconds = positionAtEpochSeconds
                    )
                }
                zone.copy(lastInside = inside, lastEvaluatedPositionAtEpochSeconds = positionAtEpochSeconds)
            }
        }
        persistGeofences(updated)
        return transitions
    }

    @Synchronized
    fun notificationEnabled(category: LocalNotificationCategory): Boolean =
        prefs.getBoolean("notification_${category.key}", true)

    @Synchronized
    fun setNotificationEnabled(category: LocalNotificationCategory, enabled: Boolean) {
        prefs.edit().putBoolean("notification_${category.key}", enabled).apply()
    }

    fun isReminderDue(reminder: VehicleReminder, mileageKm: Double?, motorHours: Double?, today: LocalDate = LocalDate.now(ZoneId.systemDefault())): Boolean = when (reminder.metric) {
        ReminderMetric.DATE -> runCatching { LocalDate.parse(reminder.target).let { !it.isAfter(today) } }.getOrDefault(false)
        ReminderMetric.MILEAGE -> reminder.target.toDoubleOrNull()?.let { target -> mileageKm?.let { it >= target } } == true
        ReminderMetric.MOTOR_HOURS -> reminder.target.toDoubleOrNull()?.let { target -> motorHours?.let { it >= target } } == true
    }

    fun isReminderEarly(
        reminder: VehicleReminder,
        mileageKm: Double?,
        motorHours: Double?,
        today: LocalDate = LocalDate.now(ZoneId.systemDefault())
    ): Boolean {
        val threshold = reminder.earlyThreshold.toDoubleOrNull()?.takeIf { it > 0.0 } ?: return false
        return when (reminder.metric) {
            ReminderMetric.DATE -> runCatching {
                val daysLeft = java.time.temporal.ChronoUnit.DAYS.between(today, LocalDate.parse(reminder.target))
                daysLeft in 1L..threshold.toLong()
            }.getOrDefault(false)
            ReminderMetric.MILEAGE -> reminder.target.toDoubleOrNull()?.let { target -> mileageKm?.let { (target - it) > 0.0 && (target - it) <= threshold } } == true
            ReminderMetric.MOTOR_HOURS -> reminder.target.toDoubleOrNull()?.let { target -> motorHours?.let { (target - it) > 0.0 && (target - it) <= threshold } } == true
        }
    }

    private fun persistGeofences(all: List<VehicleGeofence>) {
        writeArray(KEY_GEOFENCES, JSONArray().apply {
            all.forEach { zone ->
                put(JSONObject()
                    .put("id", zone.id).put("name", zone.name)
                    .put("lat", zone.latitude).put("lon", zone.longitude)
                    .put("radius", zone.radiusMeters).put("entry", zone.notifyOnEntry)
                    .put("exit", zone.notifyOnExit)
                    .put("inside", zone.lastInside ?: JSONObject.NULL)
                    .put("position_ts", zone.lastEvaluatedPositionAtEpochSeconds ?: 0L))
            }
        })
    }

    private fun readArray(key: String): List<JSONObject> = runCatching {
        val array = JSONArray(prefs.getString(key, "[]") ?: "[]")
        (0 until array.length()).mapNotNull { array.optJSONObject(it) }
    }.getOrDefault(emptyList())

    private fun writeArray(key: String, value: JSONArray) {
        prefs.edit().putString(key, value.toString()).apply()
    }

    private fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthRadius = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).let { it * it } +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).let { it * it }
        val clampedA = a.coerceIn(0.0, 1.0)
        return earthRadius * 2 * atan2(sqrt(clampedA), sqrt(1 - clampedA))
    }

    private companion object {
        const val PREFERENCES = "carsmartlock_local_vehicle_features_v1"
        const val KEY_REMINDERS = "reminders"
        const val KEY_GEOFENCES = "geofences"
    }
}

data class GeofenceTransition(
    val geofenceId: String,
    val geofenceName: String,
    val entered: Boolean,
    val shouldNotify: Boolean,
    val positionAtEpochSeconds: Long
)
