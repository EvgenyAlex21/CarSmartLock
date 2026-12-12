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

/** Boundary for the personal StarLine Open API integration. */
interface StarLineOpenApiClient {
    suspend fun authenticate(appId: String, appSecret: String, login: String, password: String)
    suspend fun restoreSession(): Boolean
    suspend fun isSessionReady(): Boolean
    suspend fun loadDevices(): List<StarLineDevice>
    suspend fun loadState(deviceId: String, forceFresh: Boolean = false): StarLineState
    /** Read-only list of controls advertised for this device model. */
    suspend fun loadControls(deviceId: String): List<StarLineControl> = emptyList()
    /** Manufacturer event archive; requested only when the user opens a time period. */
    suspend fun loadEvents(deviceId: String, periodStartEpochSeconds: Long, periodEndEpochSeconds: Long): List<StarLineRemoteEvent> = emptyList()
    /** Read-only device profile/settings data; never includes credentials or session tokens. */
    suspend fun loadDeviceSettings(deviceId: String): StarLineDeviceSettings? = null
    /** Read/write Smart Comfort options advertised by this device; each write is read-back verified. */
    suspend fun loadComfortOptions(deviceId: String): List<String> = emptyList()
    /** Full supported smart-comfort options, including enabled state and device-defined modifier bounds. */
    suspend fun loadSmartComfortOptions(deviceId: String): List<StarLineSmartComfortOption> = emptyList()
    /** Saves only the supported option fields returned by StarLine and verifies by reading them again. */
    suspend fun saveSmartComfortOptions(deviceId: String, options: List<StarLineSmartComfortOption>): List<StarLineSmartComfortOption> = emptyList()
    /** Saves the complete known remote-start DTO and verifies it through settings v4. */
    suspend fun saveRemoteStartSettings(deviceId: String, settings: StarLineRemoteStartSettings): StarLineRemoteStartSettings? = null
    /** Saves the three official shock/tilt sensitivity parameters and verifies by reading settings v4. */
    suspend fun saveSensorSettings(deviceId: String, settings: StarLineSensorSettings): StarLineSensorSettings? = null
    /** Server-side push categories for the selected device. */
    suspend fun loadPushConfig(deviceId: String): StarLinePushConfig? = null
    /** Saves the selected device's server-side push categories and returns a read-back snapshot. */
    suspend fun savePushConfig(deviceId: String, config: StarLinePushConfig): StarLinePushConfig? = null
    /** Device profile fields exposed by StarLine info endpoint. */
    suspend fun loadVehicleInfo(deviceId: String): StarLineVehicleInfo? = null
    /** Saves supported non-secret vehicle fields and returns a read-back snapshot. */
    suspend fun saveVehicleInfo(deviceId: String, info: StarLineVehicleInfo): StarLineVehicleInfo? = null
    /** SIM tariff catalogue. */
    suspend fun loadSimTariffs(deviceId: String): StarLineSimTariffCatalog? = null
    /** Activates a tariff only after a separate user confirmation in UI. Never automatically retried. */
    suspend fun connectSimTariff(deviceId: String, slot: Int, phoneNumber: String, tariffOptionId: String): StarLineTariffConnectResult =
        throw UnsupportedOperationException("Подключение тарифов не поддерживается этим клиентом.")
    /** OBD metrics and DTC list. Called only after an explicit user action. */
    suspend fun loadObdReport(deviceId: String, forceRefresh: Boolean = false): StarLineObdReport? = null
    /** GPS track for one explicitly selected day; no background polling. */
    suspend fun loadTrack(deviceId: String, beginEpochSeconds: Long, endEpochSeconds: Long): StarLineTrack? = null
    suspend fun sendCommand(deviceId: String, command: StarLineCommand): StarLineCommandResult
    /** Timed remote start: only enabled when the selected device advertises ign_start_nn. */
    suspend fun startEngineForMinutes(deviceId: String, minutes: Int): StarLineCommandResult =
        StarLineCommandResult(accepted = false, message = "Запуск с заданной продолжительностью не реализован этим клиентом.")
}

data class StarLineDevice(
    val id: String,
    val name: String,
    /** The API's numeric status is preserved as a code; it is not guessed to mean online/offline. */
    val statusCode: Int? = null,
    val activityAtEpochSeconds: Long? = null,
    val isOnline: Boolean? = null,
    val model: String? = null,
    val firmwareVersion: String? = null,
    val serialNumber: String? = null,
    /** Vehicle identifiers when StarLine includes them in the account/device snapshot. */
    val vin: String? = null,
    val registrationPlate: String? = null,
    /** Device-list capability aliases, when provided by StarLine user_info. */
    val supportedFunctions: List<String> = emptyList(),
    /** Device-list control types, when provided by StarLine user_info. */
    val supportedControlTypes: List<String> = emptyList(),
    /** Device is shared to this account rather than owned by it. Unknown share roles stay read-only. */
    val isShared: Boolean = false,
    /** Raw role names returned by StarLine; semantics are not guessed by NovaDrive. */
    val accessRoles: List<String> = emptyList(),
    /** StarLine SDK routes settings writes differently for XML-configured devices. */
    val usesXmlSettings: Boolean? = null
)

data class StarLineControl(val key: String, val title: String)

data class StarLineRemoteEvent(
    val occurredAtEpochSeconds: Long,
    val groupId: Int?,
    val type: Int?,
    val description: String?
)

data class StarLineDeviceSettings(
    val deviceName: String? = null,
    val simPhoneNumber: String? = null,
    val firmwareVersion: String? = null,
    val availableSections: List<String> = emptyList(),
    /** Sanitized primitive values from supported settings sections; secret fields are excluded. */
    val values: List<StarLineSettingValue> = emptyList(),
    val vehicleInfo: StarLineVehicleInfo? = null,
    val remoteStartSettings: StarLineRemoteStartSettings? = null,
    val sensorSettings: StarLineSensorSettings? = null,
    val webastoSettings: Map<String, String> = emptyMap(),
    val monitoringSettings: Map<String, String> = emptyMap(),
    val fetchedAtEpochSeconds: Long
)

data class StarLineSimSlot(val slot: Int, val phoneNumber: String?)

data class StarLineVehicleInfo(
    val name: String? = null,
    val phoneNumber: String? = null,
    val simSlots: List<StarLineSimSlot> = emptyList(),
    val vin: String? = null,
    val vinApproved: Boolean? = null,
    val registrationPlate: String? = null,
    val category: String? = null
)

data class StarLinePushConfig(
    val alarm: Boolean? = null,
    val antiHijackOff: Boolean? = null,
    val antiHijackOn: Boolean? = null,
    val disarm: Boolean? = null,
    val arm: Boolean? = null,
    val lowBalance: Boolean? = null,
    val general: Boolean? = null,
    val engineOff: Boolean? = null,
    val engineStart: Boolean? = null,
    val extraChannelOff: Boolean? = null,
    val extraChannelOn: Boolean? = null,
    val smartReminders: Boolean? = null,
    val communication: Boolean? = null,
    val parking: Boolean? = null,
    val reminders: Boolean? = null,
    val geofences: Boolean? = null,
    val reed: Boolean? = null
)

data class StarLineTariffOption(
    val id: String?,
    val code: String?,
    val name: String?,
    val description: String?,
    val price: Int?,
    val startsAtEpochSeconds: Long?,
    val endsAtEpochSeconds: Long?
)

data class StarLineSimTariffSlot(
    val slot: Int,
    val tariffs: List<StarLineTariffOption>,
    val connectionMethods: List<String> = emptyList()
)

data class StarLineSimTariffCatalog(
    val active: List<StarLineTariffOption>,
    val supportedSlots: List<StarLineSimTariffSlot>,
    val fetchedAtEpochSeconds: Long
)

enum class StarLineTariffConnectionState { NONE, PENDING, SUCCESS, ERROR, UNKNOWN }

data class StarLineTariffConnectResult(
    val state: StarLineTariffConnectionState,
    val slot: Int?,
    val tariffOptionId: String?,
    val requestId: String?,
    val statusAtEpochSeconds: Long?,
    val message: String?
)


data class StarLineRemoteStartTimer(
    val active: Boolean,
    val hour: Int?,
    val minute: Int?,
    val weekdays: List<Int>
)

data class StarLineRemoteStartSettings(
    val batteryStart: Double? = null,
    val batteryStartMin: Double? = null,
    val batteryStartMax: Double? = null,
    val clockStart: Int? = null,
    val enabled: Boolean? = null,
    val exists: Boolean? = null,
    val nextStart: Int? = null,
    val periodStart: Int? = null,
    val tempStart: Int? = null,
    val warmUp: Int? = null,
    val timers: List<StarLineRemoteStartTimer> = emptyList(),
    /** True only when the server actually returned a timers array; permits explicit clearing. */
    val timersSpecified: Boolean = false
)

data class StarLineSensorSettings(
    val shockLight: Int? = null,
    val shockHeavy: Int? = null,
    val tiltSensitivity: Int? = null
)

data class StarLineComfortModifier(
    val value: Int? = null,
    val type: String? = null,
    val min: Int? = null,
    val max: Int? = null,
    val step: Int? = null
)

data class StarLineSmartComfortOption(
    val id: String,
    val group: String? = null,
    val name: String? = null,
    val enabled: Boolean,
    val modifier: StarLineComfortModifier? = null
)

enum class StarLineSettingValueType { TEXT, NUMBER, BOOLEAN }

data class StarLineSettingValue(
    val section: String,
    val key: String,
    val value: String,
    /** Original JSON primitive category. Values without a typed writer remain read-only. */
    val type: StarLineSettingValueType = StarLineSettingValueType.TEXT
)

data class StarLineObdMetric(
    val value: Double? = null,
    val unit: String? = null,
    val updatedAtEpochSeconds: Long? = null
)

data class StarLineObdError(
    val code: String? = null,
    val occurredAtEpochSeconds: Long? = null,
    val descriptionRu: String? = null,
    val descriptionEn: String? = null,
    val warningLevel: Int? = null
)

data class StarLineObdReport(
    val fuel: StarLineObdMetric? = null,
    val mileage: StarLineObdMetric? = null,
    val errorCount: Int? = null,
    val errorCountUpdatedAtEpochSeconds: Long? = null,
    val errors: List<StarLineObdError> = emptyList(),
    val minimumFirmwareVersion: String? = null,
    val paramsAvailable: Boolean = false,
    val errorListAvailable: Boolean = false,
    val paramsError: String? = null,
    val errorsError: String? = null,
    val fetchedAtEpochSeconds: Long
)

data class StarLineTrackPoint(
    val latitude: Double,
    val longitude: Double,
    val timestampEpochSeconds: Long? = null,
    val directionDegrees: Double? = null,
    /** Speed sample exactly as returned by the API; StarLine's `s` has no unit in the payload. */
    val speedValue: Double? = null,
    val speedUnit: String? = null,
    /** StarLine track classifier `i`; kept raw because the enum meanings are not public here. */
    val speedIndex: Int? = null,
    /** `STOP` for a stop node; ordinary movement nodes have no type field. */
    val nodeType: String? = null,
    /** Raw `waiting_time` from a STOP node; unit is not inferred. */
    val waitingTimeRaw: Int? = null
)

data class StarLineTrack(
    val points: List<StarLineTrackPoint>,
    val beginEpochSeconds: Long,
    val endEpochSeconds: Long,
    val distanceKm: Double? = null,
    val durationSeconds: Long? = null,
    val fetchedAtEpochSeconds: Long
)

data class StarLineAlarmFlags(
    val additionalHigh: Boolean? = null,
    val additionalLow: Boolean? = null,
    val door: Boolean? = null,
    val hbrakeFlag: Boolean? = null,
    val hijack: Boolean? = null,
    val hood: Boolean? = null,
    val ignition: Boolean? = null,
    val moving: Boolean? = null,
    val pbrakeFlag: Boolean? = null,
    val shockHigh: Boolean? = null,
    val shockLow: Boolean? = null,
    val tilt: Boolean? = null,
    val trunk: Boolean? = null,
    val updatedAtEpochSeconds: Long? = null
)

data class StarLineSimBalance(
    val value: Double? = null,
    val currency: String? = null,
    val country: String? = null,
    val operator: String? = null,
    val state: String? = null,
    val slot: Int? = null,
    val mcc: Int? = null,
    val extraLowBalance: Boolean? = null,
    val hasTariffOffer: Boolean? = null,
    val updatedAtEpochSeconds: Long? = null,
    val optionExpiresAtEpochSeconds: Long? = null
)

data class StarLineElectricStatus(
    val batteryPercent: Double? = null,
    val batteryWtRaw: Double? = null,
    val isCharging: Boolean? = null
)

data class StarLineSystemExtraState(
    val lowVoltageWarning: Boolean? = null
)

data class StarLineRemoteStartCapabilities(
    val battery: Boolean? = null,
    val schedule: Boolean? = null,
    val period: Boolean? = null,
    val temperature: Boolean? = null
)

/**
 * Normalized A97 response. Fields are nullable when the device/API does not
 * provide them. Raw identifiers, phone numbers, coordinates and credentials
 * are never included in diagnostic summaries.
 */
data class StarLineState(
    val isOnline: Boolean? = null,
    val deviceAlias: String? = null,
    val deviceTypeName: String? = null,
    val deviceType: Int? = null,
    val firmwareVersion: String? = null,
    val category: String? = null,
    val batteryType: String? = null,
    val slmMode: Boolean? = null,
    val registrationDateEpochSeconds: Long? = null,
    val activityAtEpochSeconds: Long? = null,
    val commonUpdatedAtEpochSeconds: Long? = null,
    val stateUpdatedAtEpochSeconds: Long? = null,
    val positionUpdatedAtEpochSeconds: Long? = null,
    val obdUpdatedAtEpochSeconds: Long? = null,
    val fuelUpdatedAtEpochSeconds: Long? = null,
    val fuelReserveAtEpochSeconds: Long? = null,
    val mileageUpdatedAtEpochSeconds: Long? = null,
    val commonRegistrationDateEpochSeconds: Long? = null,
    val dataStatusCode: Int? = null,
    val isArmed: Boolean? = null,
    val armAuthWait: Boolean? = null,
    val armMovingPb: Boolean? = null,
    val hijackMode: Boolean? = null,
    val alarmTriggered: Boolean? = null,
    val engineRunning: Boolean? = null,
    val ignitionOn: Boolean? = null,
    val remoteStartActive: Boolean? = null,
    val remoteStartTimerRaw: Int? = null,
    val remoteStartWakeupAtEpochSeconds: Long? = null,
    val remoteStartCapabilities: StarLineRemoteStartCapabilities? = null,
    val anyDoorOpen: Boolean? = null,
    val driverDoorOpen: Boolean? = null,
    val frontPassengerDoorOpen: Boolean? = null,
    val rearLeftDoorOpen: Boolean? = null,
    val rearRightDoorOpen: Boolean? = null,
    val hoodOpen: Boolean? = null,
    val trunkOpen: Boolean? = null,
    val hbrakeFlag: Boolean? = null,
    val pbrakeFlag: Boolean? = null,
    val shockSensorBypassed: Boolean? = null,
    val tiltSensorBypassed: Boolean? = null,
    val valetMode: Boolean? = null,
    val handsFreeMode: Boolean? = null,
    val webastoActive: Boolean? = null,
    val dvrActive: Boolean? = null,
    val dvrTimerRaw: Int? = null,
    val additionalSensorBypassed: Boolean? = null,
    val highLockMode: Boolean? = null,
    val neutralGear: Boolean? = null,
    val outputActive: Boolean? = null,
    val relayActive: Boolean? = null,
    val smartComfortActive: Boolean? = null,
    val stayHomeMode: Boolean? = null,
    val superuserMode: Boolean? = null,
    val parkingPayAutoExtend: Boolean? = null,
    val parkingPayAutoStop: Boolean? = null,
    val parkingPayCity: Boolean? = null,
    val parkingPayIndicator: Boolean? = null,
    val parkingPayTimerRaw: Int? = null,
    val webastoTimerRaw: Int? = null,
    val motorHours: Double? = null,
    val generalOutput1: String? = null,
    val generalOutput2: String? = null,
    val generalOutput3: String? = null,
    val generalOutput4: String? = null,
    val alarmFlags: StarLineAlarmFlags? = null,
    val electricStatus: StarLineElectricStatus? = null,
    val systemExtraState: StarLineSystemExtraState? = null,
    val engineTemperatureCelsius: Double? = null,
    val cabinTemperatureCelsius: Double? = null,
    /** Raw values from optional heater telemetry; units are not inferred from the outline. */
    val heaterAirTemperatureRaw: Double? = null,
    val heaterLiquidTemperatureRaw: Double? = null,
    val mayakTemperatureRaw: Double? = null,
    val motorHoursResetAtEpochSeconds: Long? = null,
    val batteryVoltage: Double? = null,
    val gpsSignalLevel: Int? = null,
    val gpsSatellites: Int? = null,
    val gsmSignalLevel: Int? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val isMoving: Boolean? = null,
    val directionDegrees: Double? = null,
    val engineRpm: Int? = null,
    /** `position.s`; StarLine's native Position model maps it to speed in km/h. */
    val positionSpeedRaw: Double? = null,
    /** Raw `position.r`; retained without assigning an undocumented meaning. */
    val positionRRaw: Double? = null,
    val mileageKm: Double? = null,
    val fuelPercent: Double? = null,
    /** Raw `obd.fuel_converted`; not treated as litres without a unit contract. */
    val fuelConvertedRaw: Double? = null,
    val rangeKm: Double? = null,
    /** Only populated from the explicitly named fuel_litres field; fuel_converted is not guessed. */
    val fuelLitres: Double? = null,
    val simBalance: StarLineSimBalance? = null,
    val supportedFunctions: List<String> = emptyList(),
    val comfortOptions: List<String> = emptyList(),
    val reedSensorCount: Int = 0,
    val updatedAtEpochSeconds: Long? = null,
    /** True when a recent server response was reused to respect StarLine API quotas. */
    val isCachedResponse: Boolean = false
)

enum class StarLineCommand {
    ARM,
    DISARM,
    ARM_QUIET,
    DISARM_QUIET,
    START_ENGINE,
    STOP_ENGINE,
    HORN_AND_LIGHTS,
    UPDATE_POSITION,
    SERVICE_MODE_ENABLE,
    SERVICE_MODE_DISABLE,
    HANDS_FREE_ENABLE,
    HANDS_FREE_DISABLE,
    DISARM_TRUNK,
    PANIC,
    CALL_DEVICE,
    RESET_MOTOR_HOURS,
    WEBASTO_ENABLE,
    WEBASTO_DISABLE,
    GET_SIM_BALANCE,
    GET_SIM_BALANCE_2
}

data class StarLineCommandResult(
    /** True means the API explicitly accepted the request, not that the car changed state. */
    val accepted: Boolean,
    /** True only after a fresh state read reflects the requested state. */
    val confirmed: Boolean = false,
    val commandId: String? = null,
    val message: String? = null,
    val observedState: StarLineState? = null,
    val wasAlreadyInTargetState: Boolean = false,
    /** A transport failure after POST may mean the server received the command but its reply was lost. */
    val requestMayHaveReachedServer: Boolean = false
)

/** Optional connector; TENET keeps working when StarLine is not configured. */
class StarLineConnector(
    private val client: StarLineOpenApiClient? = null,
    private val deviceId: String? = null
) : VehicleConnector {
    override val source = VehicleSource.STARLINE

    @Volatile private var lastError: String? = null
    @Volatile private var lastSuccessfulAt: Instant? = null

    override val connectionInfo: ConnectionInfo
        get() = when {
            !isReady -> ConnectionInfo(source, ConnectionStatus.NOT_CONFIGURED, "StarLine", "Подключение необязательное · устройство ещё не выбрано")
            lastError != null -> ConnectionInfo(source, ConnectionStatus.ERROR, "StarLine", "Ошибка получения данных", lastSuccessfulAt, lastError)
            lastSuccessfulAt != null -> ConnectionInfo(source, ConnectionStatus.CONNECTED, "StarLine", "Данные устройства получены", lastSuccessfulAt)
            else -> ConnectionInfo(source, ConnectionStatus.CONFIGURED, "StarLine", "Настроено · ожидается первая проверка")
        }

    override val isReady: Boolean get() = client != null && !deviceId.isNullOrBlank()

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
                speedKph = null,
                mileageKm = sourced(state.mileageKm),
                fuelPercent = sourced(state.fuelPercent),
                fuelLitres = sourced(state.fuelLitres),
                rangeKm = sourced(state.rangeKm),
                cabinTemperatureCelsius = sourced(state.cabinTemperatureCelsius),
                engineTemperatureCelsius = sourced(state.engineTemperatureCelsius),
                engineRpm = sourced(state.engineRpm),
                motorHours = sourced(state.motorHours),
                batteryVoltage = sourced(state.batteryVoltage),
                latitude = sourced(state.latitude),
                longitude = sourced(state.longitude),
                securityArmed = sourced(state.isArmed),
                alarmTriggered = sourced(state.alarmTriggered),
                hijackMode = sourced(state.hijackMode),
                ignitionOn = sourced(state.ignitionOn),
                remoteStartActive = sourced(state.remoteStartActive),
                anyDoorOpen = sourced(state.anyDoorOpen),
                hoodOpen = sourced(state.hoodOpen),
                trunkOpen = sourced(state.trunkOpen),
                hbrakeFlag = sourced(state.hbrakeFlag),
                pbrakeFlag = sourced(state.pbrakeFlag),
                shockSensorBypassed = sourced(state.shockSensorBypassed),
                tiltSensorBypassed = sourced(state.tiltSensorBypassed),
                gpsSignalLevel = sourced(state.gpsSignalLevel),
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
            if (result.accepted) CommandExecution.Accepted(
                source = source,
                commandId = result.commandId,
                message = result.message ?: "StarLine принял команду",
                confirmed = result.confirmed
            )
            else CommandExecution.Rejected(result.message ?: "StarLine отклонил команду", source)
        } catch (error: Exception) {
            CommandExecution.Rejected(error.message?.take(240) ?: "Ошибка отправки команды StarLine", source)
        }
    }
}
