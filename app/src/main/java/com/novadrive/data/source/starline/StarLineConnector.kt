package com.novadrive.data.source.starline

import com.novadrive.data.model.CommandExecution
import com.novadrive.data.model.ConnectionInfo
import com.novadrive.data.model.ConnectionStatus
import com.novadrive.data.model.VehicleCommand
import com.novadrive.data.model.VehicleSnapshot
import com.novadrive.data.model.VehicleSource
import com.novadrive.data.source.ConnectorNotReadyException
import com.novadrive.data.source.VehicleConnector

/**
 * Contract boundary for StarLine Open API.
 * AppId/Secret and user/session tokens must never be embedded in the APK.
 * The concrete transport is deliberately withheld until the exact approved
 * API revision and its auth/command schemas are verified against the
 * developer account's documentation.
 */
interface StarLineOpenApiClient {
    suspend fun loadDevices(): List<StarLineDevice>
    suspend fun loadState(deviceId: String): StarLineState
    suspend fun sendCommand(deviceId: String, command: StarLineCommand): StarLineCommandResult
}

data class StarLineDevice(
    val id: String,
    val name: String,
    val isOnline: Boolean
)

data class StarLineState(
    val isArmed: Boolean? = null,
    val alarmTriggered: Boolean? = null,
    val engineRunning: Boolean? = null,
    val engineTemperatureCelsius: Double? = null,
    val cabinTemperatureCelsius: Double? = null,
    val batteryVoltage: Double? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val updatedAtEpochSeconds: Long? = null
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

class StarLineConnector(
    private val client: StarLineOpenApiClient? = null,
    private val deviceId: String? = null
) : VehicleConnector {
    override val source = VehicleSource.STARLINE

    override val connectionInfo: ConnectionInfo
        get() = ConnectionInfo(
            source = source,
            status = if (isReady) ConnectionStatus.CONNECTED else ConnectionStatus.NOT_CONFIGURED,
            displayName = "StarLine",
            detail = if (isReady) "Клиент и устройство настроены" else "Подключение необязательное · API ещё не настроено"
        )

    override val isReady: Boolean
        get() = client != null && !deviceId.isNullOrBlank()

    override suspend fun refresh(): VehicleSnapshot {
        val api = client ?: throw ConnectorNotReadyException("StarLine Open API не настроен.")
        val id = deviceId ?: throw ConnectorNotReadyException("Не выбрано устройство StarLine.")
        val state = api.loadState(id)
        // The timestamp is the provider's source time when present; otherwise
        // it is the instant this payload was received by the app.
        val observedAt = state.updatedAtEpochSeconds?.let(java.time.Instant::ofEpochSecond)
            ?: java.time.Instant.now()
        return VehicleSnapshot(
            engineRunning = state.engineRunning?.let {
                com.novadrive.data.model.SourcedValue(
                    it, source, observedAt
                )
            },
            cabinTemperatureCelsius = state.cabinTemperatureCelsius?.let {
                com.novadrive.data.model.SourcedValue(
                    it, source, observedAt
                )
            },
            engineTemperatureCelsius = state.engineTemperatureCelsius?.let {
                com.novadrive.data.model.SourcedValue(
                    it, source, observedAt
                )
            },
            batteryVoltage = state.batteryVoltage?.let {
                com.novadrive.data.model.SourcedValue(
                    it, source, observedAt
                )
            },
            latitude = state.latitude?.let {
                com.novadrive.data.model.SourcedValue(
                    it, source, observedAt
                )
            },
            longitude = state.longitude?.let {
                com.novadrive.data.model.SourcedValue(
                    it, source, observedAt
                )
            },
            securityArmed = state.isArmed?.let {
                com.novadrive.data.model.SourcedValue(
                    it, source, observedAt
                )
            },
            alarmTriggered = state.alarmTriggered?.let {
                com.novadrive.data.model.SourcedValue(
                    it, source, observedAt
                )
            },
            updatedAt = observedAt
        )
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
        val result = api.sendCommand(id, mapped)
        return if (result.accepted) {
            CommandExecution.Accepted(source, result.commandId, result.message ?: "StarLine принял команду")
        } else {
            CommandExecution.Rejected(result.message ?: "StarLine отклонил команду", source)
        }
    }
}
