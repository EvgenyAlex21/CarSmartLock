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
        assertNull(StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.START_ENGINE, setOf("startEngine")))
        assertNull(StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.STOP_ENGINE, setOf("ign")))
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
        assertTrue(StarLineCommandSafety.stopBlockReason(remoteStarted.copy(isMoving = true))!!.contains("движется"))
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
