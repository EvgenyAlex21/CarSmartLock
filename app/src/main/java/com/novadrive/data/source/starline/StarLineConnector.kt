package com.novadrive.data.source.starline

import com.novadrive.data.model.CommandExecution
import com.novadrive.data.model.ConnectionInfo
import com.novadrive.data.model.ConnectionStatus
import com.novadrive.data.model.SourcedValue
import com.novadrive.data.model.VehicleCommand
import com.novadrive.data.model.VehicleSnapshot
import com.novadrive.data.model.VehicleSource
import com.novadrive.data.source.ConnectorNotReadyException
import com.novadrive.data.source.VehicleConnector
import java.time.Instant

/**
 * Boundary for the personal StarLine Open API integration.
 * Read operations use published Open API examples; capability discovery is
 * marked provisional until cross-checked against the current developer portal.
 * No consumer-app-only endpoints are used here.
 */
interface StarLineOpenApiClient {
    suspend fun authenticate(appId: String, appSecret: String, login: String, password: String)
    suspend fun restoreSession(): Boolean
    suspend fun isSessionReady(): Boolean
    suspend fun loadDevices(): List<StarLineDevice>
    suspend fun loadState(deviceId: String): StarLineState
    /** Read-only list of controls advertised for this device model. */
    suspend fun loadControls(deviceId: String): List<StarLineControl> = emptyList()
    suspend fun sendCommand(deviceId: String, command: StarLineCommand): StarLineCommandResult
}

data class StarLineDevice(
    val id: String,
    val name: String,
    val isOnline: Boolean? = null,
    val model: String? = null,
    val serialNumber: String? = null
)

/** Normalized StarLine data. Only fields actually returned by the API mapper are populated. */
data class StarLineControl(
    val key: String,
    val title: String
)

data class StarLineState(
    val isOnline: Boolean? = null,
    val isArmed: Boolean? = null,
    val alarmTriggered: Boolean? = null,
    val engineRunning: Boolean? = null,
    val ignitionOn: Boolean? = null,
    val remoteStartActive: Boolean? = null,
    val anyDoorOpen: Boolean? = null,
    val hoodOpen: Boolean? = null,
    val trunkOpen: Boolean? = null,
    val handbrakeOn: Boolean? = null,
    val brakePedalPressed: Boolean? = null,
    val shockSensorBypassed: Boolean? = null,
    val tiltSensorBypassed: Boolean? = null,
    val engineTemperatureCelsius: Double? = null,
    val cabinTemperatureCelsius: Double? = null,
    val batteryVoltage: Double? = null,
    val gpsSatellites: Int? = null,
    val gsmSignalLevel: Int? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val updatedAtEpochSeconds: Long? = null,
    val mileageKm: Double? = null,
    val fuelPercent: Double? = null
)

enum class StarLineCommand {
    ARM,
    DISARM,
    START_ENGINE,
    STOP_ENGINE,
    HORN_AND_LIGHTS
}

data class StarLineCommandResult(
    val accepted: Boolean,
    val commandId: String? = null,
    val message: String? = null
)

/**
 * Adapter for one selected StarLine device. The connector is optional: TENET
 * continues to work when no StarLine hardware/account is configured.
 */
class StarLineConnector(
    private val client: StarLineOpenApiClient? = null,
    private val deviceId: String? = null
) : VehicleConnector {
    override val source = VehicleSource.STARLINE

    @Volatile private var lastError: String? = null
    @Volatile private var lastSuccessfulAt: Instant? = null

    override val connectionInfo: ConnectionInfo
        get() = when {
            !isReady -> ConnectionInfo(
                source = source,
                status = ConnectionStatus.NOT_CONFIGURED,
                displayName = "StarLine",
                detail = "Подключение необязательное · устройство ещё не выбрано"
            )
            lastError != null -> ConnectionInfo(
                source = source,
                status = ConnectionStatus.ERROR,
                displayName = "StarLine",
                detail = "Ошибка получения данных",
                lastUpdated = lastSuccessfulAt,
                lastError = lastError
            )
            lastSuccessfulAt != null -> ConnectionInfo(
                source = source,
                status = ConnectionStatus.CONNECTED,
                displayName = "StarLine",
                detail = "Устройство отвечает",
                lastUpdated = lastSuccessfulAt
            )
            else -> ConnectionInfo(
                source = source,
                status = ConnectionStatus.CONFIGURED,
                displayName = "StarLine",
                detail = "Настроено · ожидается первая проверка"
            )
        }

    override val isReady: Boolean
        get() = client != null && !deviceId.isNullOrBlank()

    suspend fun discoverDevices(): List<StarLineDevice> {
        val api = client ?: throw ConnectorNotReadyException("StarLine Open API не настроен.")
        return api.loadDevices()
    }

    override suspend fun refresh(): VehicleSnapshot {
        val api = client ?: throw ConnectorNotReadyException("StarLine Open API не настроен.")
        val id = deviceId ?: throw ConnectorNotReadyException("Не выбрано устройство StarLine.")
        return try {
            val state = api.loadState(id)
            val observedAt = state.updatedAtEpochSeconds?.let(Instant::ofEpochSecond) ?: Instant.now()
            lastSuccessfulAt = Instant.now()
            lastError = null
            fun <T> sourced(value: T?): SourcedValue<T>? = value?.let { SourcedValue(it, source, observedAt) }
            VehicleSnapshot(
                isOnline = sourced(state.isOnline),
                engineRunning = sourced(state.engineRunning),
                mileageKm = sourced(state.mileageKm),
                fuelPercent = sourced(state.fuelPercent),
                ignitionOn = sourced(state.ignitionOn),
                remoteStartActive = sourced(state.remoteStartActive),
                cabinTemperatureCelsius = sourced(state.cabinTemperatureCelsius),
                engineTemperatureCelsius = sourced(state.engineTemperatureCelsius),
                batteryVoltage = sourced(state.batteryVoltage),
                latitude = sourced(state.latitude),
                longitude = sourced(state.longitude),
                securityArmed = sourced(state.isArmed),
                alarmTriggered = sourced(state.alarmTriggered),
                anyDoorOpen = sourced(state.anyDoorOpen),
                hoodOpen = sourced(state.hoodOpen),
                trunkOpen = sourced(state.trunkOpen),
                handbrakeOn = sourced(state.handbrakeOn),
                brakePedalPressed = sourced(state.brakePedalPressed),
                shockSensorBypassed = sourced(state.shockSensorBypassed),
                tiltSensorBypassed = sourced(state.tiltSensorBypassed),
                gpsSatellites = sourced(state.gpsSatellites),
                gsmSignalLevel = sourced(state.gsmSignalLevel),
                updatedAt = observedAt
            )
        } catch (error: Exception) {
            lastError = error.message?.take(240) ?: error::class.java.simpleName
            throw error
        }
    }

    override suspend fun execute(command: VehicleCommand): CommandExecution {
        val api = client ?: return CommandExecution.Rejected("StarLine Open API не настроен.", source)
        val id = deviceId ?: return CommandExecution.Rejected("Не выбрано устройство StarLine.", source)
        val mapped = when (command) {
            VehicleCommand.ARM_SECURITY -> StarLineCommand.ARM
            VehicleCommand.DISARM_SECURITY -> StarLineCommand.DISARM
            VehicleCommand.START_ENGINE -> StarLineCommand.START_ENGINE
            VehicleCommand.STOP_ENGINE -> StarLineCommand.STOP_ENGINE
            VehicleCommand.HORN_AND_LIGHTS -> StarLineCommand.HORN_AND_LIGHTS
            else -> return CommandExecution.Rejected("Эта команда не маршрутизируется через StarLine.", source)
        }
        return try {
            val result = api.sendCommand(id, mapped)
            if (result.accepted) {
                CommandExecution.Accepted(source, result.commandId, result.message ?: "StarLine принял команду")
            } else {
                CommandExecution.Rejected(result.message ?: "StarLine отклонил команду", source)
            }
        } catch (error: Exception) {
            CommandExecution.Rejected(
                reason = error.message?.take(240) ?: "Ошибка отправки команды StarLine",
                source = source
            )
        }
    }
}
