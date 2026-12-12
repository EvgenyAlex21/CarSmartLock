import com.novadrive.data.source.starline.*

fun main() {
    val available = mapOf(
        StarLineCommand.HORN_AND_LIGHTS to "poke",
        StarLineCommand.UPDATE_POSITION to "update_position",
        StarLineCommand.SERVICE_MODE_ENABLE to "valet",
        StarLineCommand.SERVICE_MODE_DISABLE to "valet",
        StarLineCommand.HANDS_FREE_ENABLE to "hfree",
        StarLineCommand.HANDS_FREE_DISABLE to "hfree",
        StarLineCommand.DISARM_TRUNK to "disarm_trunk",
        StarLineCommand.PANIC to "panic",
        StarLineCommand.GET_SIM_BALANCE to "getbalance",
        StarLineCommand.WEBASTO_ENABLE to "webasto",
        StarLineCommand.WEBASTO_DISABLE to "webasto"
    )
    check(available.all { (command, alias) ->
        StarLineCommandProtocol.requiredAlias(command) == alias &&
            StarLineCommandProtocol.resolveActionCommand(command, setOf(alias))?.type == alias &&
            StarLineCommandProtocol.resolveActionCommand(command, emptySet()) == null
    })
    check(StarLineCommandProtocol.requiredAlias(StarLineCommand.ARM_QUIET) == "arm_start_quiet или arm_quiet")
    check(StarLineCommandProtocol.requiredAlias(StarLineCommand.DISARM_QUIET) == "arm_stop_quiet или arm_quiet")
    check(StarLineCommandProtocol.resolveActionCommand(StarLineCommand.ARM_QUIET, setOf("arm_start_quiet"))?.let { it.type == "arm_start_quiet" && it.value == 1 } == true)
    check(StarLineCommandProtocol.resolveActionCommand(StarLineCommand.DISARM_QUIET, setOf("arm_stop_quiet"))?.let { it.type == "arm_stop_quiet" && it.value == 1 } == true)
    check(StarLineCommandProtocol.resolveActionCommand(StarLineCommand.ARM_QUIET, setOf("arm_quiet"))?.let { it.type == "arm_quiet" && it.value == 1 } == true)
    check(StarLineCommandProtocol.resolveActionCommand(StarLineCommand.DISARM_QUIET, setOf("arm_quiet"))?.let { it.type == "arm_quiet" && it.value == 0 } == true)
    check(StarLineCommandProtocol.resolveActionCommand(StarLineCommand.ARM_QUIET, emptySet()) == null)
    check(StarLineCommandProtocol.resolveActionCommand(StarLineCommand.DISARM_QUIET, emptySet()) == null)
    check(StarLineCommandProtocol.resolveActionCommand(StarLineCommand.SERVICE_MODE_ENABLE, setOf("valet"))?.value == 1)
    check(StarLineCommandProtocol.resolveActionCommand(StarLineCommand.SERVICE_MODE_DISABLE, setOf("valet"))?.value == 0)
    check(StarLineCommandProtocol.resolveActionCommand(StarLineCommand.HANDS_FREE_ENABLE, setOf("hfree"))?.value == 1)
    check(StarLineCommandProtocol.resolveActionCommand(StarLineCommand.HANDS_FREE_DISABLE, setOf("hfree"))?.value == 0)
    check(StarLineCommandProtocol.resolveActionCommand(StarLineCommand.WEBASTO_ENABLE, setOf("webasto"))?.let { it.type == "webasto" && it.value == 1 } == true)
    check(StarLineCommandProtocol.resolveActionCommand(StarLineCommand.WEBASTO_DISABLE, setOf("webasto"))?.let { it.type == "webasto" && it.value == 0 } == true)
    check(StarLineCommandProtocol.resolveActionCommand(StarLineCommand.WEBASTO_ENABLE, emptySet()) == null)

    check(StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.START_ENGINE, setOf("ign")) == StarLineWireCommand("ign_start", "ign_start", 1))
    check(StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.STOP_ENGINE, setOf("ign")) == StarLineWireCommand("ign_stop", "ign_stop", 1))
    check(StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.START_ENGINE, setOf("ign", "ign_start")) == StarLineWireCommand("ign_start", "ign_start", 1))
    check(StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.STOP_ENGINE, setOf("ign", "ign_stop")) == StarLineWireCommand("ign_stop", "ign_stop", 1))
    check(StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.START_ENGINE, setOf("ign_start_nn")) == null)
    check(StarLineCommandProtocol.supportsEngineStart(setOf("ign")))
    check(StarLineCommandProtocol.supportsEngineStop(setOf("ign")))
    check(StarLineCommandProtocol.supportsEngineStart(setOf("ign_start")))
    check(StarLineCommandProtocol.supportsEngineStop(setOf("ign_stop")))
    check(StarLineCommandProtocol.requiredAlias(StarLineCommand.START_ENGINE).orEmpty().contains("ign"))
    check(StarLineCommandProtocol.requiredAlias(StarLineCommand.STOP_ENGINE).orEmpty().contains("ign"))

    val safe = StarLineState(
        isOnline = true,
        isMoving = false,
        anyDoorOpen = false,
        hoodOpen = false,
        trunkOpen = false,
        engineRunning = false,
        remoteStartActive = false,
        isArmed = false
    )
    check(StarLineCommandSafety.startBlockReason(safe) == null)
    check(StarLineCommandSafety.startBlockReason(safe.copy(isOnline = null)) == null)
    check(StarLineCommandSafety.startBlockReason(safe.copy(isOnline = false)) != null)
    check(StarLineCommandSafety.startBlockReason(safe.copy(isMoving = null)) != null)
    check(StarLineCommandSafety.startBlockReason(safe.copy(hoodOpen = true)) != null)
    check(StarLineCommandSafety.startBlockReason(safe.copy(remoteStartActive = null)) == null)
    check(StarLineCommandSafety.startBlockReason(safe.copy(remoteStartActive = true)) != null)
    check(StarLineCommandSafety.armQuietBlockReason(safe) == null)
    check(StarLineCommandSafety.armQuietBlockReason(safe.copy(isMoving = null)) != null)
    check(StarLineCommandSafety.armQuietBlockReason(safe.copy(isOnline = null)) == null)
    check(StarLineCommandSafety.armQuietBlockReason(safe.copy(isOnline = false)) != null)
    check(StarLineCommandSafety.disarmQuietBlockReason(safe.copy(isOnline = null, isArmed = true)) == null)
    check(StarLineCommandSafety.disarmQuietBlockReason(safe.copy(isOnline = false, isArmed = true)) != null)
    check(StarLineCommandSafety.disarmQuietBlockReason(safe.copy(isArmed = true)) == null)
    check(StarLineCommandSafety.disarmQuietBlockReason(safe.copy(isArmed = false)) != null)
    check(StarLineCommandSafety.isConfirmed(StarLineCommand.WEBASTO_ENABLE, safe.copy(webastoActive = true)))
    check(StarLineCommandSafety.isConfirmed(StarLineCommand.WEBASTO_DISABLE, safe.copy(webastoActive = false)))

    val nowEpochSeconds = System.currentTimeMillis() / 1_000L
    val remoteStarted = safe.copy(
        engineRunning = true,
        remoteStartActive = true,
        isArmed = true,
        isMoving = false,
        positionUpdatedAtEpochSeconds = nowEpochSeconds,
        positionSpeedRaw = 0.0
    )
    check(StarLineCommandSafety.stopBlockReason(remoteStarted) == null)
    check(StarLineCommandSafety.stopBlockReason(remoteStarted.copy(isOnline = null)) == null)
    // A stale true is_move bit must not veto an explicit active remote-start state.
    check(StarLineCommandSafety.stopBlockReason(remoteStarted.copy(isMoving = true, positionUpdatedAtEpochSeconds = nowEpochSeconds - 900L)) != null)
    // A fresh positive speed still blocks STOP, even if r_start is active.
    check(StarLineCommandSafety.stopBlockReason(remoteStarted.copy(isMoving = false, positionSpeedRaw = 4.0)) != null)
    val appOwnedRun = safe.copy(
        engineRunning = true,
        remoteStartActive = false,
        isMoving = false,
        positionUpdatedAtEpochSeconds = nowEpochSeconds,
        positionSpeedRaw = 0.0
    )
    // A97 engine-running telemetry plus fresh standstill is enough for the user's explicit STOP.
    // The local NovaDrive ownership marker must not be required after app upgrades.
    check(StarLineCommandSafety.stopBlockReason(appOwnedRun) == null)
    check(StarLineCommandSafety.stopBlockReason(appOwnedRun.copy(positionUpdatedAtEpochSeconds = nowEpochSeconds - 900L)) != null)
    // A local history marker cannot authorize stopping an engine the A97 says is off.
    check(StarLineCommandSafety.stopBlockReason(safe) != null)
    val remoteFlagOnly = safe.copy(remoteStartActive = true, engineRunning = false, isMoving = false,
        positionUpdatedAtEpochSeconds = nowEpochSeconds, positionSpeedRaw = 0.0)
    check(StarLineCommandSafety.stopBlockReason(remoteFlagOnly) == null)

    val parkedFresh = safe.copy(isMoving = false, positionUpdatedAtEpochSeconds = 1_000L)
    check(StarLinePositionFreshness.isFresh(parkedFresh, 1_100L))
    check(StarLinePositionFreshness.currentMovement(parkedFresh, 1_100L) == false)
    val staleMoving = parkedFresh.copy(isMoving = true, positionUpdatedAtEpochSeconds = 400L)
    check(!StarLinePositionFreshness.isFresh(staleMoving, 1_100L))
    check(StarLinePositionFreshness.currentMovement(staleMoving, 1_100L) == null)
    val conflictingFlagAtStandstill = parkedFresh.copy(isMoving = true, positionSpeedRaw = 0.0)
    check(StarLinePositionFreshness.currentMovement(conflictingFlagAtStandstill, 1_100L) == false)
    check(StarLinePositionFreshness.hasMovementFlagSpeedConflict(conflictingFlagAtStandstill, 1_100L))
    val movingBySpeed = parkedFresh.copy(isMoving = false, positionSpeedRaw = 8.0)
    check(StarLinePositionFreshness.currentMovement(movingBySpeed, 1_100L) == true)
    val fallbackToFlag = parkedFresh.copy(positionSpeedRaw = null, isMoving = false)
    check(StarLinePositionFreshness.currentMovement(fallbackToFlag, 1_100L) == false)
    check(StarLineCommandSafety.startBlockReason(safe.copy(isMoving = true), requireFreshMovement = false) == null)
    check(StarLineCommandSafety.startBlockReason(safe.copy(isMoving = true)) != null)

    println("STARLINE_ACTIVE_COMMAND_PROTOCOL_AND_SAFETY_OK")
}
