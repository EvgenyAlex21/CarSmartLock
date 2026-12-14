package com.carsmartlock.data.model

import java.time.Instant

enum class VehicleSource {
    TENET,
    STARLINE
}

/** Selected providers for this vehicle. TENET means OEM IOV only; it does not imply StarLine. */
enum class VehicleIntegrationMode {
    TENET,
    STARLINE,
    TENET_AND_STARLINE;

    fun includes(source: VehicleSource): Boolean = when (this) {
        TENET -> source == VehicleSource.TENET
        STARLINE -> source == VehicleSource.STARLINE
        TENET_AND_STARLINE -> true
    }
}

enum class ConnectionStatus {
    NOT_CONFIGURED,
    NEEDS_APPROVAL,
    NEEDS_AUTHENTICATION,
    SDK_REQUIRED,
    CONNECTING,
    CONFIGURED,
    CONNECTED,
    OFFLINE,
    ERROR
}

data class ConnectionInfo(
    val source: VehicleSource,
    val status: ConnectionStatus,
    val displayName: String,
    val detail: String? = null,
    val lastUpdated: Instant? = null,
    val lastError: String? = null
)

data class SourcedValue<T>(
    val value: T,
    val source: VehicleSource,
    val observedAt: Instant,
    val isStale: Boolean = false
)

data class TireState(
    val pressureBar: Double? = null,
    val temperatureCelsius: Double? = null,
    val alarm: Boolean? = null
)

data class DoorState(
    val frontLeftOpen: Boolean? = null,
    val frontRightOpen: Boolean? = null,
    val rearLeftOpen: Boolean? = null,
    val rearRightOpen: Boolean? = null,
    val hoodOpen: Boolean? = null,
    val trunkOpen: Boolean? = null,
    val windowsOpen: Boolean? = null
)

data class VehicleSnapshot(
    val vin: String? = null,
    val isOnline: SourcedValue<Boolean>? = null,
    val engineRunning: SourcedValue<Boolean>? = null,
    val speedKph: SourcedValue<Double>? = null,
    val mileageKm: SourcedValue<Double>? = null,
    val fuelPercent: SourcedValue<Double>? = null,
    val fuelLitres: SourcedValue<Double>? = null,
    val rangeKm: SourcedValue<Double>? = null,
    val cabinTemperatureCelsius: SourcedValue<Double>? = null,
    val engineTemperatureCelsius: SourcedValue<Double>? = null,
    val engineRpm: SourcedValue<Int>? = null,
    val motorHours: SourcedValue<Double>? = null,
    val batteryVoltage: SourcedValue<Double>? = null,
    val batteryPercent: SourcedValue<Double>? = null,
    val averageFuelConsumptionLPer100Km: SourcedValue<Double>? = null,
    val driverSetTemperatureCelsius: SourcedValue<Double>? = null,
    val passengerSetTemperatureCelsius: SourcedValue<Double>? = null,
    val latitude: SourcedValue<Double>? = null,
    val longitude: SourcedValue<Double>? = null,
    val doors: SourcedValue<DoorState>? = null,
                                                                               
    val doorsLocked: SourcedValue<Boolean>? = null,
    val tires: Map<String, SourcedValue<TireState>> = emptyMap(),
    val securityArmed: SourcedValue<Boolean>? = null,
    val alarmTriggered: SourcedValue<Boolean>? = null,
    val hijackMode: SourcedValue<Boolean>? = null,
    val ignitionOn: SourcedValue<Boolean>? = null,
    val remoteStartActive: SourcedValue<Boolean>? = null,
    val anyDoorOpen: SourcedValue<Boolean>? = null,
    val hoodOpen: SourcedValue<Boolean>? = null,
    val trunkOpen: SourcedValue<Boolean>? = null,
    val hbrakeFlag: SourcedValue<Boolean>? = null,
    val pbrakeFlag: SourcedValue<Boolean>? = null,
    val shockSensorBypassed: SourcedValue<Boolean>? = null,
    val tiltSensorBypassed: SourcedValue<Boolean>? = null,
    val gpsSignalLevel: SourcedValue<Int>? = null,
    val gpsSatellites: SourcedValue<Int>? = null,
    val gsmSignalLevel: SourcedValue<Int>? = null,
    val updatedAt: Instant? = null,
    val lastError: String? = null
)

enum class VehicleCommand {
    START_ENGINE,
    STOP_ENGINE,
    LOCK_DOORS,
    UNLOCK_DOORS,
    OPEN_TRUNK,
    ARM_SECURITY,
    DISARM_SECURITY,
    HORN_AND_LIGHTS,
    START_CLIMATE,
    STOP_CLIMATE
}

sealed interface CommandExecution {
    data class Accepted(
        val source: VehicleSource,
        val commandId: String? = null,
        val message: String = "Команда принята системой",
                                                                                   
        val confirmed: Boolean = false
    ) : CommandExecution

    data class Rejected(
        val reason: String,
        val source: VehicleSource? = null
    ) : CommandExecution
}

/**
 * Returns the freshest available value from TENET IOV and StarLine.
 * TENET values carry their own observation timestamp; StarLine values use
 * the timestamp of the last StarLine state response.
 */
fun <T> preferNewestTelemetryValue(
    tenetValue: SourcedValue<T>?,
    starLineValue: T?,
    starLineObservedAt: Instant?
): T? {
    if (tenetValue == null) return starLineValue
    if (starLineValue == null) return tenetValue.value
    if (starLineObservedAt == null || tenetValue.observedAt >= starLineObservedAt) {
        return tenetValue.value
    }
    return starLineValue
}

data class UnifiedVehicleState(
    val snapshot: VehicleSnapshot,
    val connections: List<ConnectionInfo>,
    val isPreview: Boolean = false
)
