package com.novadrive.data.source.starline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StarLineEngineCommandTest {
    @Test
    fun engineCommandsRequirePerDeviceAliasesAndUsePublishedPayloads() {
        assertEquals(
            StarLineWireCommand("ign_start", "ign_start", 1),
            StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.START_ENGINE, setOf("ign_start"))
        )
        assertEquals(
            StarLineWireCommand("ign_stop", "ign_stop", 1),
            StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.STOP_ENGINE, setOf("ign_stop"))
        )
        // The official StarLine 2 command model uses `ign` as an engine toggle.
        assertEquals(
            StarLineWireCommand("ign", "ign", 1),
            StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.START_ENGINE, setOf("ign"))
        )
        assertEquals(
            StarLineWireCommand("ign", "ign", 0),
            StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.STOP_ENGINE, setOf("ign"))
        )
        // `ign_start_nn` needs an additional minutes parameter and is not a plain toggle.
        assertNull(StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.START_ENGINE, setOf("ign_start_nn")))
        // If both ignition and the dedicated remote-start alias are advertised,
        // the dedicated alias is the only one used for remote engine operations.
        assertEquals(
            StarLineWireCommand("ign_start", "ign_start", 1),
            StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.START_ENGINE, setOf("ign", "ign_start"))
        )
        assertEquals(
            StarLineWireCommand("ign_stop", "ign_stop", 1),
            StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.STOP_ENGINE, setOf("ign", "ign_stop"))
        )
        assertNull(StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.START_ENGINE, setOf("startEngine")))
        assertNull(StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.STOP_ENGINE, setOf("startEngine")))
    }

    @Test
    fun startingRequiresFreshStationaryAndClosedVehicleState() {
        val ready = StarLineState(
            isOnline = true,
            isMoving = false,
            anyDoorOpen = false,
            hoodOpen = false,
            trunkOpen = false,
            engineRunning = false,
            remoteStartActive = false
        )
        assertNull(StarLineCommandSafety.startBlockReason(ready))
        assertEquals(
            "Запуск заблокирован: нет подтверждения, что автомобиль стоит.",
            StarLineCommandSafety.startBlockReason(ready.copy(isMoving = null))
        )
        assertTrue(StarLineCommandSafety.startBlockReason(ready.copy(hoodOpen = true))!!.contains("капота"))
        // The separate remote-start flag can be omitted by a firmware family;
        // a confirmed stopped engine is sufficient unless the flag is explicitly active.
        assertNull(StarLineCommandSafety.startBlockReason(ready.copy(remoteStartActive = null)))
        assertTrue(StarLineCommandSafety.startBlockReason(ready.copy(remoteStartActive = true))!!.contains("уже активен"))
    }

    @Test
    fun stoppingOnlyAllowsConfirmedRemoteStartWhileStationary() {
        val remoteStarted = StarLineState(
            isOnline = true,
            isMoving = false,
            engineRunning = true,
            remoteStartActive = true
        )
        assertNull(StarLineCommandSafety.stopBlockReason(remoteStarted))
        assertTrue(StarLineCommandSafety.stopBlockReason(remoteStarted.copy(remoteStartActive = false))!!.contains("только подтверждённый"))
        assertNull(StarLineCommandSafety.stopBlockReason(remoteStarted.copy(remoteStartActive = false), genericIgnToggle = true))
        assertTrue(StarLineCommandSafety.stopBlockReason(remoteStarted.copy(isMoving = true), genericIgnToggle = true)!!.contains("стоит"))
    }

    @Test
    fun stateConfirmationMatchesRequestedEngineOperation() {
        assertTrue(StarLineCommandSafety.isConfirmed(StarLineCommand.START_ENGINE, StarLineState(engineRunning = true)))
        assertTrue(StarLineCommandSafety.isConfirmed(
            StarLineCommand.STOP_ENGINE,
            StarLineState(engineRunning = false, remoteStartActive = false)
        ))
    }
}
