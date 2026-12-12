package com.novadrive.data

import com.novadrive.data.model.ConnectionInfo
import com.novadrive.data.model.UnifiedVehicleState
import com.novadrive.data.model.VehicleSnapshot
import com.novadrive.data.source.VehicleConnector
import com.novadrive.domain.VehicleAggregator
import java.time.Instant

/** Combines independent provider snapshots without erasing their provenance. */
class UnifiedVehicleRepository(
    private val tenet: VehicleConnector,
    private val starLine: VehicleConnector,
    private val aggregator: VehicleAggregator = VehicleAggregator()
) {
    suspend fun refresh(): UnifiedVehicleState {
        val tenetSnapshot = runCatching { tenet.refresh() }.getOrNull() ?: VehicleSnapshot()
        val starLineSnapshot = if (starLine.isReady) {
            runCatching { starLine.refresh() }.getOrNull() ?: VehicleSnapshot()
        } else {
            VehicleSnapshot()
        }

        val latest = maxOfOrNull(
            listOfNotNull(tenetSnapshot.updatedAt, starLineSnapshot.updatedAt)
        )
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
            rangeKm = aggregator.newest(tenetSnapshot.rangeKm, starLineSnapshot.rangeKm),
            cabinTemperatureCelsius = aggregator.newest(
                tenetSnapshot.cabinTemperatureCelsius,
                starLineSnapshot.cabinTemperatureCelsius
            ),
            engineTemperatureCelsius = aggregator.newest(
                tenetSnapshot.engineTemperatureCelsius,
                starLineSnapshot.engineTemperatureCelsius
            ),
            batteryVoltage = aggregator.newest(tenetSnapshot.batteryVoltage, starLineSnapshot.batteryVoltage),
            latitude = aggregator.newest(tenetSnapshot.latitude, starLineSnapshot.latitude),
            longitude = aggregator.newest(tenetSnapshot.longitude, starLineSnapshot.longitude),
            doors = aggregator.newest(tenetSnapshot.doors, starLineSnapshot.doors),
            tires = combinedTires,
            securityArmed = aggregator.newest(tenetSnapshot.securityArmed, starLineSnapshot.securityArmed),
            alarmTriggered = aggregator.newest(tenetSnapshot.alarmTriggered, starLineSnapshot.alarmTriggered),
            updatedAt = latest
        )

        return UnifiedVehicleState(
            snapshot = combined,
            connections = listOf(tenet.connectionInfo, starLine.connectionInfo),
            isPreview = false
        )
    }

    private fun maxOfOrNull(instants: List<Instant>): Instant? = instants.maxOrNull()
}
