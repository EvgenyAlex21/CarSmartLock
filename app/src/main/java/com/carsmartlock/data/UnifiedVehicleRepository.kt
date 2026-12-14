package com.carsmartlock.data

import com.carsmartlock.data.model.ConnectionInfo
import com.carsmartlock.data.model.ConnectionStatus
import com.carsmartlock.data.model.UnifiedVehicleState
import com.carsmartlock.data.model.VehicleSnapshot
import com.carsmartlock.data.source.VehicleConnector
import com.carsmartlock.domain.VehicleAggregator
import java.time.Instant

                                                                                    
class UnifiedVehicleRepository(
    private val tenet: VehicleConnector,
    private val starLine: VehicleConnector,
    private val aggregator: VehicleAggregator = VehicleAggregator()
) {
    suspend fun refresh(): UnifiedVehicleState {
        val tenetResult = if (tenet.isReady) refreshSafely(tenet) else ProviderResult(
            snapshot = VehicleSnapshot(),
            connection = tenet.connectionInfo
        )
        val starLineResult = if (starLine.isReady) refreshSafely(starLine) else ProviderResult(
            snapshot = VehicleSnapshot(),
            connection = starLine.connectionInfo
        )

        val tenetSnapshot = tenetResult.snapshot
        val starLineSnapshot = starLineResult.snapshot
        val latest = listOfNotNull(tenetSnapshot.updatedAt, starLineSnapshot.updatedAt).maxOrNull()
        val tireKeys = tenetSnapshot.tires.keys + starLineSnapshot.tires.keys
        val combinedTires = tireKeys.mapNotNull { key ->
            aggregator.newest(tenetSnapshot.tires[key], starLineSnapshot.tires[key])?.let { key to it }
        }.toMap()

        val combined = VehicleSnapshot(
            vin = tenetSnapshot.vin ?: starLineSnapshot.vin,
            isOnline = aggregator.newest(tenetSnapshot.isOnline, starLineSnapshot.isOnline),
            engineRunning = aggregator.newest(tenetSnapshot.engineRunning, starLineSnapshot.engineRunning),
            speedKph = aggregator.newest(tenetSnapshot.speedKph, starLineSnapshot.speedKph),
            mileageKm = aggregator.newest(tenetSnapshot.mileageKm, starLineSnapshot.mileageKm),
            fuelPercent = aggregator.newest(tenetSnapshot.fuelPercent, starLineSnapshot.fuelPercent),
            fuelLitres = aggregator.newest(tenetSnapshot.fuelLitres, starLineSnapshot.fuelLitres),
            rangeKm = aggregator.newest(tenetSnapshot.rangeKm, starLineSnapshot.rangeKm),
            cabinTemperatureCelsius = aggregator.newest(tenetSnapshot.cabinTemperatureCelsius, starLineSnapshot.cabinTemperatureCelsius),
            engineTemperatureCelsius = aggregator.newest(tenetSnapshot.engineTemperatureCelsius, starLineSnapshot.engineTemperatureCelsius),
            driverSetTemperatureCelsius = aggregator.newest(tenetSnapshot.driverSetTemperatureCelsius, starLineSnapshot.driverSetTemperatureCelsius),
            passengerSetTemperatureCelsius = aggregator.newest(tenetSnapshot.passengerSetTemperatureCelsius, starLineSnapshot.passengerSetTemperatureCelsius),
            steeringWheelHeating = aggregator.newest(tenetSnapshot.steeringWheelHeating, starLineSnapshot.steeringWheelHeating),
            batteryVoltage = aggregator.newest(tenetSnapshot.batteryVoltage, starLineSnapshot.batteryVoltage),
            latitude = aggregator.newest(tenetSnapshot.latitude, starLineSnapshot.latitude),
            longitude = aggregator.newest(tenetSnapshot.longitude, starLineSnapshot.longitude),
            doors = aggregator.newest(tenetSnapshot.doors, starLineSnapshot.doors),
            doorsLocked = aggregator.newest(tenetSnapshot.doorsLocked, starLineSnapshot.doorsLocked),
            tires = combinedTires,
            securityArmed = aggregator.newest(tenetSnapshot.securityArmed, starLineSnapshot.securityArmed),
            alarmTriggered = aggregator.newest(tenetSnapshot.alarmTriggered, starLineSnapshot.alarmTriggered),
            hijackMode = aggregator.newest(tenetSnapshot.hijackMode, starLineSnapshot.hijackMode),
            ignitionOn = aggregator.newest(tenetSnapshot.ignitionOn, starLineSnapshot.ignitionOn),
            remoteStartActive = aggregator.newest(tenetSnapshot.remoteStartActive, starLineSnapshot.remoteStartActive),
            anyDoorOpen = aggregator.newest(tenetSnapshot.anyDoorOpen, starLineSnapshot.anyDoorOpen),
            hoodOpen = aggregator.newest(tenetSnapshot.hoodOpen, starLineSnapshot.hoodOpen),
            trunkOpen = aggregator.newest(tenetSnapshot.trunkOpen, starLineSnapshot.trunkOpen),
            hbrakeFlag = aggregator.newest(tenetSnapshot.hbrakeFlag, starLineSnapshot.hbrakeFlag),
            pbrakeFlag = aggregator.newest(tenetSnapshot.pbrakeFlag, starLineSnapshot.pbrakeFlag),
            shockSensorBypassed = aggregator.newest(tenetSnapshot.shockSensorBypassed, starLineSnapshot.shockSensorBypassed),
            tiltSensorBypassed = aggregator.newest(tenetSnapshot.tiltSensorBypassed, starLineSnapshot.tiltSensorBypassed),
            gpsSignalLevel = aggregator.newest(tenetSnapshot.gpsSignalLevel, starLineSnapshot.gpsSignalLevel),
            gpsSatellites = aggregator.newest(tenetSnapshot.gpsSatellites, starLineSnapshot.gpsSatellites),
            gsmSignalLevel = aggregator.newest(tenetSnapshot.gsmSignalLevel, starLineSnapshot.gsmSignalLevel),
            updatedAt = latest
        )

        return UnifiedVehicleState(
            snapshot = combined,
            connections = listOf(tenetResult.connection, starLineResult.connection),
            isPreview = false
        )
    }

    private suspend fun refreshSafely(connector: VehicleConnector): ProviderResult = try {
        ProviderResult(connector.refresh(), connector.connectionInfo)
    } catch (error: Exception) {
        val base = connector.connectionInfo
        ProviderResult(
            snapshot = VehicleSnapshot(),
            connection = base.copy(
                status = if (base.status == ConnectionStatus.NOT_CONFIGURED) base.status else ConnectionStatus.ERROR,
                detail = "Не удалось обновить данные",
                lastError = error.message?.take(240) ?: error::class.java.simpleName
            )
        )
    }

    private data class ProviderResult(
        val snapshot: VehicleSnapshot,
        val connection: ConnectionInfo
    )
}
