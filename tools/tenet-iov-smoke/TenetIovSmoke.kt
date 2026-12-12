import com.carsmartlock.data.model.ConnectionStatus
import com.carsmartlock.data.model.VehicleCommand
import com.carsmartlock.data.model.CommandExecution
import com.carsmartlock.data.model.VehicleSource
import com.carsmartlock.data.source.tenet.TenetCommandStage
import com.carsmartlock.data.source.tenet.TenetConnector
import com.carsmartlock.data.source.tenet.TenetIovFeatureCatalog
import com.carsmartlock.data.source.tenet.TenetIovEvidence
import com.carsmartlock.data.source.tenet.TenetIovVehicleState
import com.carsmartlock.data.source.tenet.TenetSecret
import com.carsmartlock.data.source.tenet.TenetIovSessionMaterial
import com.carsmartlock.data.source.tenet.TenetIovAction
import com.carsmartlock.data.source.tenet.IovWindowState
import com.carsmartlock.data.source.tenet.TenetIovSdkPort
import com.carsmartlock.data.source.tenet.TenetCommandResult
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import java.time.Instant

private fun <T> runSuspend(block: suspend () -> T): T {
    var outcome: Result<T>? = null
    block.startCoroutine(object : Continuation<T> {
        override val context = EmptyCoroutineContext
        override fun resumeWith(result: Result<T>) { outcome = result }
    })
    return checkNotNull(outcome) { "Expected synchronous completion in smoke fixture." }.getOrThrow()
}


private class FakeTenetIovSdk : TenetIovSdkPort {
    override var isInitialized: Boolean = true
    var currentState = TenetIovVehicleState(doorsUnlocked = true)
    var afterCommandState: TenetIovVehicleState? = null
    var nextStage = TenetCommandStage.SYNCSUCCESS
    var executeCalls = 0

    override suspend fun initialize(session: TenetIovSessionMaterial): String = "OK"
    override suspend fun getVehicleState(): TenetIovVehicleState = currentState
    override fun listenToStateUpdates(listener: (TenetIovVehicleState) -> Unit): AutoCloseable = AutoCloseable { }
    override suspend fun execute(action: TenetIovAction): TenetCommandResult {
        executeCalls += 1
        afterCommandState?.let { currentState = it }
        return TenetCommandResult(nextStage, "test-command", vehicleState = null)
    }
    override fun setNewToken(token: TenetSecret) = Unit
    override fun setNewTaskId(taskId: String): Boolean = true
    override fun removeAllStateListeners() = Unit
    override fun logout() = Unit
}

fun main() = runSuspend {
    val tokenValue = "test-token-must-not-leak"
    val secret = TenetSecret.from(tokenValue)
    check(secret.toString().contains("REDACTED"))

    val session = TenetIovSessionMaterial(
        vin = "VIN-DO-NOT-LOG",
        token = secret,
        accountId = "ACCOUNT-DO-NOT-LOG",
        environmentKey = 1.0,
        channelId = 24.0,
        taskId = "TASK-DO-NOT-LOG"
    )
    val sessionText = session.toString()
    check("VIN-DO-NOT-LOG" !in sessionText)
    check("ACCOUNT-DO-NOT-LOG" !in sessionText)
    check("TASK-DO-NOT-LOG" !in sessionText)
    check(tokenValue !in sessionText)
    check(runCatching {
        TenetIovSessionMaterial("VIN", secret, "ACCOUNT", 1.5, 24.0)
    }.isFailure) // the native bridge truncates these Double values to Int; fractional codes are rejected

    check(TenetIovFeatureCatalog.ownerConfirmed.map { it.id }.toSet() == setOf("engine_start", "door_lock", "door_unlock", "climate"))
    check(TenetIovFeatureCatalog.features.any { it.id == "power_trunk" && it.evidence == TenetIovEvidence.VEHICLE_SUPPORT_UNVERIFIED })

    check(TenetCommandStage.SYNCSUCCESS.confirmsCompletion)
    check(TenetCommandStage.SECONDASYNCSUCCESS.confirmsCompletion)
    check(!TenetCommandStage.FIRSTASYNCSUCCESS.confirmsCompletion)
    check(TenetCommandStage.FIRSTASYNCTIMEOUT.isAmbiguous)
    check(TenetCommandStage.UNKNOWN.isAmbiguous)

    val observedAt = Instant.parse("2026-12-10T00:50:00Z")
    val mapped = TenetIovVehicleState(
        vin = "TEST-VIN",
        observedAt = observedAt,
        isOnline = true,
        speedRaw = 0.0,
        mileageRaw = 1234.5,
        remainingFuelRaw = 47.0,
        remainingFuelRangeRaw = 280.0,
        lat = 55.75,
        lon = 37.61,
        frontLeftDoorOpen = false,
        frontRightDoorOpen = true,
        rearLeftDoorOpen = null,
        rearRightDoorOpen = false,
        hoodOpen = false,
        trunkDoorOpen = false,
        antiTheftMode = true,
        alarm = false,
        driverSetTemperatureRaw = 22.0
    ).toVehicleSnapshot()

    check(mapped.latitude?.value == 55.75)
    check(mapped.longitude?.value == 37.61)
    check(mapped.mileageKm == null) // mileage unit is not assumed
    check(mapped.rangeKm == null) // range unit is not assumed
    check(mapped.fuelPercent == null) // raw fuel must not be guessed as percent
    check(mapped.cabinTemperatureCelsius == null) // setpoint is not measured cabin temperature
    check(mapped.doors?.value?.frontRightOpen == true)
    check(mapped.doors?.value?.rearLeftOpen == null)
    check(mapped.anyDoorOpen?.value == true)
    check(mapped.updatedAt == observedAt)

    // A boolean ON flag cannot confirm a numeric heater/defrost level requested by the DTO.
    val partialWindshield = TenetIovVehicleState(windshieldHeating = true)
    check(partialWindshield.confirmsTarget(TenetIovAction.EnableWindshieldHeating(levelRaw = 2.0)) == null)
    val partialRearDefrost = TenetIovVehicleState(rearWindowAirDefrost = true)
    check(partialRearDefrost.confirmsTarget(TenetIovAction.EnableRearDefrost(levelRaw = 2.0)) == null)

    val partialDoorSnapshot = TenetIovVehicleState(frontLeftDoorOpen = false).toVehicleSnapshot()
    check(partialDoorSnapshot.anyDoorOpen == null) // an unknown rear door is not assumed closed
    val partialWindowSnapshot = TenetIovVehicleState(driverWindowState = IovWindowState.CLOSED)
        .toVehicleSnapshot()
    check(partialWindowSnapshot.doors?.value?.windowsOpen != false) // unknown windows are not assumed closed

    val connector = TenetConnector()
    check(!connector.isReady)
    check(connector.connectionInfo.status == ConnectionStatus.SDK_REQUIRED)
    val rejected = connector.execute(VehicleCommand.LOCK_DOORS)
    check(rejected is com.carsmartlock.data.model.CommandExecution.Rejected)
    check(rejected.source == com.carsmartlock.data.model.VehicleSource.TENET)

    val trunkRejected = connector.execute(VehicleCommand.OPEN_TRUNK)
    check(trunkRejected is com.carsmartlock.data.model.CommandExecution.Rejected)

    // A terminal command is only confirmed after a fresh VehicleState read-back.
    val commandSdk = FakeTenetIovSdk().apply {
        afterCommandState = TenetIovVehicleState(doorsUnlocked = false)
    }
    val commandConnector = TenetConnector(sdk = commandSdk)
    val locked = runSuspend { commandConnector.executeAction(TenetIovAction.LockDoors) }
    check(locked is CommandExecution.Accepted && locked.confirmed)
    check(commandSdk.executeCalls == 1)
    val duplicateLock = runSuspend { commandConnector.executeAction(TenetIovAction.LockDoors) }
    check(duplicateLock is CommandExecution.Rejected)
    check(commandSdk.executeCalls == 1) // already in target state; no repeated send

    // First async success is intermediate. A later fresh state clears the pending guard,
    // and the subsequent attempt is rejected as a no-op because the car is already locked.
    val pendingSdk = FakeTenetIovSdk().apply {
        nextStage = TenetCommandStage.FIRSTASYNCSUCCESS
    }
    val pendingConnector = TenetConnector(sdk = pendingSdk)
    val intermediate = runSuspend { pendingConnector.executeAction(TenetIovAction.LockDoors) }
    check(intermediate is CommandExecution.Accepted && !intermediate.confirmed)
    check(pendingSdk.executeCalls == 1)
    val duplicatePending = runSuspend { pendingConnector.executeAction(TenetIovAction.LockDoors) }
    check(duplicatePending is CommandExecution.Rejected)
    check(pendingSdk.executeCalls == 1)
    pendingSdk.currentState = TenetIovVehicleState(doorsUnlocked = false)
    runSuspend { pendingConnector.refresh() }
    val confirmedByLaterRead = runSuspend { pendingConnector.executeAction(TenetIovAction.LockDoors) }
    check(confirmedByLaterRead is CommandExecution.Rejected)
    check(pendingSdk.executeCalls == 1)

    // One-shot actions without a stable VehicleState field require explicit manual review
    // before another action can be sent.
    val oneShotSdk = FakeTenetIovSdk()
    val oneShotConnector = TenetConnector(sdk = oneShotSdk)
    val horn = runSuspend { oneShotConnector.executeAction(TenetIovAction.HornAndBlink) }
    check(horn is CommandExecution.Accepted && !horn.confirmed)
    check(oneShotSdk.executeCalls == 1)
    val repeatedHorn = runSuspend { oneShotConnector.executeAction(TenetIovAction.HornAndBlink) }
    check(repeatedHorn is CommandExecution.Rejected)
    check(oneShotSdk.executeCalls == 1)
    check(oneShotConnector.acknowledgeUnresolvedAfterManualReview())

    secret.close()
    check(runCatching { secret.use { it.size } }.isFailure)

    println("TENET_IOV_CONTRACT_SMOKE_OK")
}
