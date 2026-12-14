package com.carsmartlock.data.source.tenet

import com.carsmartlock.data.model.DoorState
import com.carsmartlock.data.model.SourcedValue
import com.carsmartlock.data.model.TireState
import com.carsmartlock.data.model.VehicleSnapshot
import com.carsmartlock.data.model.VehicleSource
import java.time.Instant

   
                                                                                                    
                                                                                                
   
class TenetSecret private constructor(private var chars: CharArray) : AutoCloseable {
    companion object {
        fun from(value: String): TenetSecret = TenetSecret(value.toCharArray())
    }

    @Synchronized
    fun <T> use(block: (CharArray) -> T): T {
        check(chars.isNotEmpty()) { "Secret has already been cleared." }
        return block(chars)
    }

    @Synchronized
    override fun close() {
        chars.fill('\u0000')
        chars = CharArray(0)
    }

    override fun toString(): String = "[REDACTED]"
}

   
                                                                                           
                                                                                            
   
data class TenetIovSessionMaterial(
    val vin: String,
    val token: TenetSecret,
    val accountId: String,
    val environmentKey: Double,
    val channelId: Double,
    val taskId: String? = null
) {
    init {
        require(vin.isNotBlank()) { "VIN is required." }
        require(accountId.isNotBlank()) { "IOV accountId is required." }
        require(environmentKey.isFinite()) { "A verified IOV environmentKey is required." }
        require(channelId.isFinite()) { "A verified IOV channelId is required." }
        require(environmentKey.isWholeIntCode()) { "IOV environmentKey must be a verified integer code." }
        require(channelId.isWholeIntCode()) { "IOV channelId must be a verified integer code." }
    }

    override fun toString(): String =
        "TenetIovSessionMaterial(vin=[REDACTED], token=[REDACTED], accountId=[REDACTED], " +
            "environmentKey=$environmentKey, channelId=$channelId, taskId=${if (taskId.isNullOrBlank()) "[NONE]" else "[REDACTED]"})"

    private fun Double.isWholeIntCode(): Boolean =
        this >= Int.MIN_VALUE.toDouble() && this <= Int.MAX_VALUE.toDouble() && this == toInt().toDouble()
}

enum class TenetIovEnvironment {
    PRODUCTION_RU,
    OTHER_PROVIDER_DEFINED
}

enum class TenetCommandStage {
    CHECKSUCCESS,
    CHECKFAIL,
    LOCALFIRSTASYNCTIMEOUT,
    LOCALSECONDASYNCTIMEOUT,
    SYNCSUCCESS,
    SYNCFAIL,
    FIRSTASYNCSUCCESS,
    FIRSTASYNCFAIL,
    FIRSTASYNCTIMEOUT,
    SECONDASYNCSUCCESS,
    SECONDASYNCFAIL,
    SECONDASYNCTIMEOUT,
    UNKNOWN;

       
                                                                                      
                                                                       
       
    val confirmsCompletion: Boolean
        get() = this == CHECKSUCCESS || this == SYNCSUCCESS || this == SECONDASYNCSUCCESS

    val isAmbiguous: Boolean
        get() = this == LOCALFIRSTASYNCTIMEOUT || this == LOCALSECONDASYNCTIMEOUT ||
            this == FIRSTASYNCTIMEOUT || this == SECONDASYNCTIMEOUT || this == UNKNOWN
}

data class TenetCommandResult(
    val stage: TenetCommandStage,
    val commandId: String?,
    val reasons: List<TenetCommandReason> = emptyList(),
    val vehicleState: TenetIovVehicleState? = null
) {
    val confirmed: Boolean get() = stage.confirmsCompletion
}

data class TenetCommandReason(
    val code: String,
    val modelId: String? = null
)

                                                                                  
sealed interface TenetIovAction {
    data class StartEngine(val durationRaw: Double? = null) : TenetIovAction
    data object StopEngine : TenetIovAction
    data object LockDoors : TenetIovAction
    data object UnlockDoors : TenetIovAction
    data object UnlockTrunkDoor : TenetIovAction
    data object OpenPowerTrunkDoor : TenetIovAction
    data object ClosePowerTrunkDoor : TenetIovAction
    data object OpenWindows : TenetIovAction
    data object CloseWindows : TenetIovAction
    data object VentilateWindows : TenetIovAction
    data class OpenSunroof(val type: SunroofKind) : TenetIovAction
    data class CloseSunroof(val type: SunroofKind) : TenetIovAction
    data class TiltSunroof(val type: SunroofKind) : TenetIovAction
    data class ControlClimate(val settings: ClimateSettings) : TenetIovAction
    data class ControlSeatsClimate(val settings: SeatClimateSettings) : TenetIovAction
    data class OnePressHeating(val settings: OnePressHeatingSettings) : TenetIovAction
    data class OnePressCooling(val settings: OnePressCoolingSettings) : TenetIovAction
    data object EnableAntiTheft : TenetIovAction
    data object DisableAntiTheft : TenetIovAction
    data object GetAntiTheftAlarmState : TenetIovAction
    data object HornAndBlink : TenetIovAction
    data object EnableSteeringWheelHeating : TenetIovAction
    data object DisableSteeringWheelHeating : TenetIovAction
    data class EnableWindshieldHeating(val levelRaw: Double) : TenetIovAction
    data object DisableWindshieldHeating : TenetIovAction
    data class EnableRearDefrost(val levelRaw: Double) : TenetIovAction
    data object DisableRearDefrost : TenetIovAction
    data object GetLocation : TenetIovAction
    data object EnableVehicleLocation : TenetIovAction
    data object DisableVehicleLocation : TenetIovAction
}

enum class SunroofKind { ELECTRIC, PANORAMIC }
enum class IovClimateLevel { OFF, LOW, COMMON, HIGH }
enum class IovAirQuality { FRESH, LEVEL1, LEVEL2, LEVEL3, LEVEL4, LEVEL5 }
enum class IovChargeState { NOTCHARGING, CHARGING, COMPLETED }
enum class IovScheduledChargeState { NOTCHARGING, HEATING, CHARGING, FAILED, COMPLETED }

data class ClimateSettings(
    val enabled: Boolean,
    val temperatureRaw: Double,
    val durationRaw: Double,
    val autoConditioner: Boolean,
    val driverSeatHeating: IovClimateLevel = IovClimateLevel.OFF,
    val passengerSeatHeating: IovClimateLevel = IovClimateLevel.OFF,
    val leftSeatHeating: IovClimateLevel = IovClimateLevel.OFF,
    val rightSeatHeating: IovClimateLevel = IovClimateLevel.OFF,
    val driverSeatVentilation: IovClimateLevel = IovClimateLevel.OFF,
    val passengerSeatVentilation: IovClimateLevel = IovClimateLevel.OFF,
    val leftSeatVentilation: IovClimateLevel = IovClimateLevel.OFF,
    val rightSeatVentilation: IovClimateLevel = IovClimateLevel.OFF,
    val airPurification: Boolean? = null,
    val windshieldHeating: Boolean? = null,
    val windshieldDefrost: Boolean? = null,
    val rearDefrost: Boolean? = null
) {
    init {
        require(temperatureRaw.isFinite())
        require(durationRaw.isFinite())
    }
}

data class SeatClimateSettings(
    val durationRaw: Double,
    val driverHeating: IovClimateLevel,
    val passengerHeating: IovClimateLevel,
    val leftHeating: IovClimateLevel,
    val rightHeating: IovClimateLevel,
    val driverVentilation: IovClimateLevel,
    val passengerVentilation: IovClimateLevel,
    val leftVentilation: IovClimateLevel,
    val rightVentilation: IovClimateLevel
) {
    init { require(durationRaw.isFinite()) }
}

data class OnePressHeatingSettings(
    val temperatureRaw: Double,
    val durationRaw: Double,
    val autoConditioner: Boolean,
    val enableAirConditioner: Boolean? = null,
    val enableSteeringWheelHeating: Boolean?,
    val enableWindshieldHeating: Boolean?,
    val rearDefrost: Boolean?,
    val driverSeatHeating: IovClimateLevel,
    val passengerSeatHeating: IovClimateLevel,
    val leftSeatHeating: IovClimateLevel,
    val rightSeatHeating: IovClimateLevel
) {
    init { require(temperatureRaw.isFinite() && durationRaw.isFinite()) }
}

data class OnePressCoolingSettings(
    val temperatureRaw: Double,
    val durationRaw: Double,
    val autoConditioner: Boolean,
    val enableAirConditioner: Boolean? = null,
    val driverSeatVentilation: IovClimateLevel,
    val passengerSeatVentilation: IovClimateLevel,
    val leftSeatVentilation: IovClimateLevel,
    val rightSeatVentilation: IovClimateLevel
) {
    init { require(temperatureRaw.isFinite() && durationRaw.isFinite()) }
}

enum class IovWindowState { CLOSED, OPEN, VENTILATION }
enum class IovSunroofState { CLOSED, OPEN, TILTED, VENTILATION }
enum class IovPowerTrunkState { CLOSED, LOCKED, MANUAL, OPEN, STOPPED, UNLOCKED }

   
                                                                                            
                                                                
   
data class TenetIovVehicleState(
    val vin: String? = null,
    val observedAt: Instant = Instant.now(),
    val timestampRaw: Double? = null,
    val isOnline: Boolean? = null,
    val engineState: Boolean? = null,
    val speedRaw: Double? = null,
    val mileageRaw: Double? = null,
    val electricMileageRaw: Double? = null,
    val hybridMileageRaw: Double? = null,
    val averageSpeedRaw: Double? = null,
    val averageFuelConsumptionRaw: Double? = null,
    val averageEnergyConsumptionRaw: Double? = null,
    val remainingFuelRaw: Double? = null,
    val remainingFuelRangeRaw: Double? = null,
    val remainingElectricRangeRaw: Double? = null,
    val dynamicElectricRangeRaw: Double? = null,
    val remainingBatteryRaw: Double? = null,
    val remainingChargeTimeRaw: Double? = null,
    val parkingRemainingMinutesRaw: Double? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    val frontLeftDoorOpen: Boolean? = null,
    val frontRightDoorOpen: Boolean? = null,
    val rearLeftDoorOpen: Boolean? = null,
    val rearRightDoorOpen: Boolean? = null,
    val doorsUnlocked: Boolean? = null,
    val hoodOpen: Boolean? = null,
    val trunkDoorOpen: Boolean? = null,
    val driverWindowState: IovWindowState? = null,
    val passengerWindowState: IovWindowState? = null,
    val leftWindowState: IovWindowState? = null,
    val rightWindowState: IovWindowState? = null,
    val antiTheftMode: Boolean? = null,
    val alarm: Boolean? = null,
    val frontConditioner: Boolean? = null,
    val driverSetTemperatureRaw: Double? = null,
    val passengerSetTemperatureRaw: Double? = null,
    val airPurification: Boolean? = null,
    val airQuality: IovAirQuality? = null,
    val driverSeatHeatingLevel: IovClimateLevel? = null,
    val passengerSeatHeatingLevel: IovClimateLevel? = null,
    val leftSeatHeatingLevel: IovClimateLevel? = null,
    val middleSeatHeatingLevel: IovClimateLevel? = null,
    val rightSeatHeatingLevel: IovClimateLevel? = null,
    val driverVentilationLevel: IovClimateLevel? = null,
    val passengerVentilationLevel: IovClimateLevel? = null,
    val leftVentilationLevel: IovClimateLevel? = null,
    val middleVentilationLevel: IovClimateLevel? = null,
    val rightVentilationLevel: IovClimateLevel? = null,
    val steeringWheelHeating: Boolean? = null,
    val windshieldHeating: Boolean? = null,
    val windshieldAirDefrost: Boolean? = null,
    val rearWindowAirDefrost: Boolean? = null,
    val sideMirrorHeatingLevel: IovClimateLevel? = null,
    val leftFrontTirePressureRaw: Double? = null,
    val rightFrontTirePressureRaw: Double? = null,
    val leftRearTirePressureRaw: Double? = null,
    val rightRearTirePressureRaw: Double? = null,
    val leftFrontTireTemperatureRaw: Double? = null,
    val rightFrontTireTemperatureRaw: Double? = null,
    val leftRearTireTemperatureRaw: Double? = null,
    val rightRearTireTemperatureRaw: Double? = null,
    val leftFrontTireAlarm: Boolean? = null,
    val rightFrontTireAlarm: Boolean? = null,
    val leftRearTireAlarm: Boolean? = null,
    val rightRearTireAlarm: Boolean? = null,
    val leftFrontTireTempAlarm: Boolean? = null,
    val rightFrontTireTempAlarm: Boolean? = null,
    val leftRearTireTempAlarm: Boolean? = null,
    val rightRearTireTempAlarm: Boolean? = null,
    val lowBattery: Boolean? = null,
    val lowFuel: Boolean? = null,
    val badBatteryHealth: Boolean? = null,
    val isParkingEnabled: Boolean? = null,
    val isPowerOnCounting: Boolean? = null,
    val chargeGun: Boolean? = null,
    val chargeState: IovChargeState? = null,
    val scheduledChargeState: IovScheduledChargeState? = null,
    val powerTrunkDoorState: IovPowerTrunkState? = null,
    val sunroofState: IovSunroofState? = null
) {
       
                                                                                           
                                                                                           
                                                           
       
    fun confirmsTarget(action: TenetIovAction): Boolean? {
        fun sameRaw(actual: Double?, expected: Double): Boolean? = actual?.let { kotlin.math.abs(it - expected) <= 0.05 }
        fun sameLevel(actual: IovClimateLevel?, expected: IovClimateLevel): Boolean? =
            actual?.let { it == expected }
        fun optionalBoolean(expected: Boolean?, actual: Boolean?): Boolean? =
            if (expected == null) true else actual?.let { it == expected }
        fun allKnown(values: List<Boolean?>): Boolean? = when {
            values.any { it == false } -> false
            values.all { it == true } -> true
            else -> null
        }
        fun windowTarget(target: IovWindowState): Boolean? = allKnown(
            listOf(driverWindowState, passengerWindowState, leftWindowState, rightWindowState)
                .map { it?.let { state -> state == target } }
        )
        fun temperatureTarget(target: Double): Boolean? = allKnown(
            listOf(sameRaw(driverSetTemperatureRaw, target), sameRaw(passengerSetTemperatureRaw, target))
        )
        return when (action) {
            is TenetIovAction.StartEngine -> engineState
            TenetIovAction.StopEngine -> engineState?.not()
            TenetIovAction.LockDoors -> doorsUnlocked?.not()
            TenetIovAction.UnlockDoors -> doorsUnlocked
            TenetIovAction.UnlockTrunkDoor -> powerTrunkDoorState?.let { it == IovPowerTrunkState.UNLOCKED }
            TenetIovAction.OpenPowerTrunkDoor -> powerTrunkDoorState?.let { it == IovPowerTrunkState.OPEN }
            TenetIovAction.ClosePowerTrunkDoor -> powerTrunkDoorState?.let { it == IovPowerTrunkState.CLOSED }
            TenetIovAction.OpenWindows -> windowTarget(IovWindowState.OPEN)
            TenetIovAction.CloseWindows -> windowTarget(IovWindowState.CLOSED)
            TenetIovAction.VentilateWindows -> windowTarget(IovWindowState.VENTILATION)
            is TenetIovAction.OpenSunroof -> sunroofState?.let { it == IovSunroofState.OPEN }
            is TenetIovAction.CloseSunroof -> sunroofState?.let { it == IovSunroofState.CLOSED }
            is TenetIovAction.TiltSunroof -> sunroofState?.let { it == IovSunroofState.TILTED }
            is TenetIovAction.ControlClimate -> allKnown(listOf(
                frontConditioner?.let { it == action.settings.enabled },
                temperatureTarget(action.settings.temperatureRaw),
                sameLevel(driverSeatHeatingLevel, action.settings.driverSeatHeating),
                sameLevel(passengerSeatHeatingLevel, action.settings.passengerSeatHeating),
                sameLevel(leftSeatHeatingLevel, action.settings.leftSeatHeating),
                sameLevel(rightSeatHeatingLevel, action.settings.rightSeatHeating),
                sameLevel(driverVentilationLevel, action.settings.driverSeatVentilation),
                sameLevel(passengerVentilationLevel, action.settings.passengerSeatVentilation),
                sameLevel(leftVentilationLevel, action.settings.leftSeatVentilation),
                sameLevel(rightVentilationLevel, action.settings.rightSeatVentilation),
                optionalBoolean(action.settings.airPurification, airPurification),
                optionalBoolean(action.settings.windshieldHeating, windshieldHeating),
                optionalBoolean(action.settings.windshieldDefrost, windshieldAirDefrost),
                optionalBoolean(action.settings.rearDefrost, rearWindowAirDefrost),
                                                                                         
                                                                                   
                null
            ))
            is TenetIovAction.ControlSeatsClimate -> allKnown(listOf(
                sameLevel(driverSeatHeatingLevel, action.settings.driverHeating),
                sameLevel(passengerSeatHeatingLevel, action.settings.passengerHeating),
                sameLevel(leftSeatHeatingLevel, action.settings.leftHeating),
                sameLevel(rightSeatHeatingLevel, action.settings.rightHeating),
                sameLevel(driverVentilationLevel, action.settings.driverVentilation),
                sameLevel(passengerVentilationLevel, action.settings.passengerVentilation),
                sameLevel(leftVentilationLevel, action.settings.leftVentilation),
                sameLevel(rightVentilationLevel, action.settings.rightVentilation)
            ))
            is TenetIovAction.OnePressHeating -> allKnown(listOf(
                temperatureTarget(action.settings.temperatureRaw),
                optionalBoolean(action.settings.enableAirConditioner, frontConditioner),
                optionalBoolean(action.settings.enableSteeringWheelHeating, steeringWheelHeating),
                optionalBoolean(action.settings.enableWindshieldHeating, windshieldHeating),
                optionalBoolean(action.settings.rearDefrost, rearWindowAirDefrost),
                                                                                                  
                null,
                sameLevel(driverSeatHeatingLevel, action.settings.driverSeatHeating),
                sameLevel(passengerSeatHeatingLevel, action.settings.passengerSeatHeating),
                sameLevel(leftSeatHeatingLevel, action.settings.leftSeatHeating),
                sameLevel(rightSeatHeatingLevel, action.settings.rightSeatHeating)
            ))
            is TenetIovAction.OnePressCooling -> allKnown(listOf(
                temperatureTarget(action.settings.temperatureRaw),
                optionalBoolean(action.settings.enableAirConditioner, frontConditioner),
                                                                                                  
                null,
                sameLevel(driverVentilationLevel, action.settings.driverSeatVentilation),
                sameLevel(passengerVentilationLevel, action.settings.passengerSeatVentilation),
                sameLevel(leftVentilationLevel, action.settings.leftSeatVentilation),
                sameLevel(rightVentilationLevel, action.settings.rightSeatVentilation)
            ))
            TenetIovAction.EnableAntiTheft -> antiTheftMode
            TenetIovAction.DisableAntiTheft -> antiTheftMode?.not()
            TenetIovAction.EnableSteeringWheelHeating -> steeringWheelHeating
            TenetIovAction.DisableSteeringWheelHeating -> steeringWheelHeating?.not()
                                                                                             
                                                                                   
            is TenetIovAction.EnableWindshieldHeating -> null
            TenetIovAction.DisableWindshieldHeating -> windshieldHeating?.not()
            is TenetIovAction.EnableRearDefrost -> null
            TenetIovAction.DisableRearDefrost -> rearWindowAirDefrost?.not()
                                                                                               
                                                                                                   
            TenetIovAction.GetAntiTheftAlarmState,
            TenetIovAction.HornAndBlink,
            TenetIovAction.GetLocation,
            TenetIovAction.EnableVehicleLocation,
            TenetIovAction.DisableVehicleLocation -> null
        }
    }

    fun requiresStateConfirmation(action: TenetIovAction): Boolean = when (action) {
        TenetIovAction.GetAntiTheftAlarmState,
        TenetIovAction.HornAndBlink,
        TenetIovAction.GetLocation,
        TenetIovAction.EnableVehicleLocation,
        TenetIovAction.DisableVehicleLocation -> false
        else -> true
    }

    fun toVehicleSnapshot(): VehicleSnapshot {
        val at = observedAt
        fun <T> sourced(value: T?): SourcedValue<T>? = value?.let { SourcedValue(it, VehicleSource.TENET, at) }
        val hasAnyDoorValue = listOf(frontLeftDoorOpen, frontRightDoorOpen, rearLeftDoorOpen, rearRightDoorOpen, hoodOpen, trunkDoorOpen).any { it != null }
        val windowStates = listOf(driverWindowState, passengerWindowState, leftWindowState, rightWindowState)
        val windowsOpen = when {
            windowStates.any { it != null && it != IovWindowState.CLOSED } -> true
            windowStates.all { it == IovWindowState.CLOSED } -> false
            else -> null
        }
        val doorValue = if (hasAnyDoorValue || windowsOpen != null) {
            DoorState(
                frontLeftOpen = frontLeftDoorOpen,
                frontRightOpen = frontRightDoorOpen,
                rearLeftOpen = rearLeftDoorOpen,
                rearRightOpen = rearRightDoorOpen,
                hoodOpen = hoodOpen,
                trunkOpen = trunkDoorOpen,
                windowsOpen = windowsOpen
            )
        } else null
        val doorFlags = listOf(frontLeftDoorOpen, frontRightDoorOpen, rearLeftDoorOpen, rearRightDoorOpen)
        val anyDoorOpenValue = when {
            doorFlags.any { it == true } -> true
            doorFlags.all { it == false } -> false
            else -> null
        }
        val tireValues = linkedMapOf(
            "front_left" to TireState(leftFrontTirePressureRaw.finiteOrNull()?.takeIf { it > 0.0 }, leftFrontTireTemperatureRaw.finiteOrNull(), leftFrontTireAlarm),
            "front_right" to TireState(rightFrontTirePressureRaw.finiteOrNull()?.takeIf { it > 0.0 }, rightFrontTireTemperatureRaw.finiteOrNull(), rightFrontTireAlarm),
            "rear_left" to TireState(leftRearTirePressureRaw.finiteOrNull()?.takeIf { it > 0.0 }, leftRearTireTemperatureRaw.finiteOrNull(), leftRearTireAlarm),
            "rear_right" to TireState(rightRearTirePressureRaw.finiteOrNull()?.takeIf { it > 0.0 }, rightRearTireTemperatureRaw.finiteOrNull(), rightRearTireAlarm)
        ).filterValues { it.pressureBar != null || it.temperatureCelsius != null || it.alarm != null }
            .mapValues { (_, value) -> sourced(value)!! }

        return VehicleSnapshot(
            vin = vin,
            isOnline = sourced(isOnline),
            engineRunning = sourced(engineState),
            speedKph = sourced(speedRaw.finiteOrNull()?.takeIf { it >= 0.0 }),
            mileageKm = sourced(mileageRaw.finiteOrNull()?.takeIf { it >= 0.0 }),
            fuelPercent = sourced(remainingFuelRaw.finiteOrNull()?.takeIf { it in 0.0..100.0 }),
            rangeKm = sourced(remainingFuelRangeRaw.finiteOrNull()?.takeIf { it >= 0.0 }),
            batteryPercent = sourced(remainingBatteryRaw.finiteOrNull()?.takeIf { it in 0.0..100.0 }),
            averageFuelConsumptionLPer100Km = sourced(averageFuelConsumptionRaw.finiteOrNull()?.takeIf { it >= 0.0 }),
            driverSetTemperatureCelsius = sourced(driverSetTemperatureRaw.finiteOrNull()),
            passengerSetTemperatureCelsius = sourced(passengerSetTemperatureRaw.finiteOrNull()),
            latitude = sourced(lat.finiteOrNull()?.takeIf { it in -90.0..90.0 }),
            longitude = sourced(lon.finiteOrNull()?.takeIf { it in -180.0..180.0 }),
            doors = sourced(doorValue),
            doorsLocked = sourced(doorsUnlocked?.not()),
            tires = tireValues,
            securityArmed = sourced(antiTheftMode),
            alarmTriggered = sourced(alarm),
            anyDoorOpen = sourced(anyDoorOpenValue),
            hoodOpen = sourced(hoodOpen),
            trunkOpen = sourced(trunkDoorOpen),
            updatedAt = at
        )
    }
}

                                                                                            
private fun Double?.finiteOrNull(): Double? = this?.takeIf { it.isFinite() }

interface TenetIovSdkPort {
    val isInitialized: Boolean

    /** VIN the SDK session was initialized for. Must be explicit; null is not a wildcard. */
    val activeVin: String? get() = null
    suspend fun initialize(session: TenetIovSessionMaterial): String
    suspend fun getVehicleState(): TenetIovVehicleState
    fun listenToStateUpdates(listener: (TenetIovVehicleState) -> Unit): AutoCloseable

    /**
     * Must be backed by the selected VIN's real capabilities and the current account's
     * authorization. The fail-closed default intentionally exposes no remote controls.
     * Merely finding a method in a decompiled bridge is not capability evidence.
     */
    fun supports(action: TenetIovAction): Boolean = false

    suspend fun execute(action: TenetIovAction): TenetCommandResult
    fun setNewToken(token: TenetSecret)
    fun setNewTaskId(taskId: String): Boolean
    fun removeAllStateListeners()
    fun logout()
}
