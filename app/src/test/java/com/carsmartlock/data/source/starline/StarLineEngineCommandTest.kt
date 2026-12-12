package com.carsmartlock.data.source.starline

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
                                                                           
                                                                      
        assertEquals(
            StarLineWireCommand("ign_start", "ign_start", 1),
            StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.START_ENGINE, setOf("ign"))
        )
        assertEquals(
            StarLineWireCommand("ign_stop", "ign_stop", 1),
            StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.STOP_ENGINE, setOf("ign"))
        )
                                                                                    
        assertNull(StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.START_ENGINE, setOf("ign_start_nn")))
                                                                                         
                                                                    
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
    fun timedEngineStartRequiresExactAliasAndOfficialMinutesRange() {
        assertEquals(
            StarLineTimedEngineCommand("ign_start_nn", 5),
            StarLineCommandProtocol.resolveTimedEngineStart(5, setOf("ign_start_nn"))
        )
        assertEquals(
            StarLineTimedEngineCommand("ign_start_nn", 60),
            StarLineCommandProtocol.resolveTimedEngineStart(60, setOf("ign_start_nn"))
        )
        assertNull(StarLineCommandProtocol.resolveTimedEngineStart(4, setOf("ign_start_nn")))
        assertNull(StarLineCommandProtocol.resolveTimedEngineStart(61, setOf("ign_start_nn")))
        assertNull(StarLineCommandProtocol.resolveTimedEngineStart(20, setOf("ign")))
        assertTrue(StarLineCommandProtocol.supportsTimedEngineStart(setOf("ign_start_nn")))
        assertTrue(!StarLineCommandProtocol.supportsTimedEngineStart(setOf("ign_start")))
    }

    @Test
    fun startingBlocksExplicitlyUnsafeStateButAllowsMissingOptionalTelemetry() {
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
        assertNull(StarLineCommandSafety.startBlockReason(ready.copy(isMoving = null)))
        assertTrue(StarLineCommandSafety.startBlockReason(ready.copy(isMoving = true))!!.contains("движение"))
        assertTrue(StarLineCommandSafety.startBlockReason(ready.copy(hoodOpen = true))!!.contains("капота"))
                                                                              
                                                                                         
        assertNull(StarLineCommandSafety.startBlockReason(ready.copy(remoteStartActive = null)))
        assertTrue(StarLineCommandSafety.startBlockReason(ready.copy(remoteStartActive = true))!!.contains("уже активен"))
    }

    @Test
    fun stoppingRequiresConfirmedActiveEngineAndFreshStandstill() {
        val now = java.time.Instant.now().epochSecond
        val remoteStarted = StarLineState(
            isOnline = true,
            isMoving = false,
            positionUpdatedAtEpochSeconds = now,
            positionSpeedRaw = 0.0,
            engineRunning = true,
            remoteStartActive = true
        )
        assertNull(StarLineCommandSafety.stopBlockReason(remoteStarted))
        assertNull(StarLineCommandSafety.stopBlockReason(remoteStarted.copy(remoteStartActive = false)))
        assertTrue(StarLineCommandSafety.stopBlockReason(remoteStarted.copy(isMoving = true, positionSpeedRaw = 6.0))!!.contains("движение"))
        assertTrue(StarLineCommandSafety.stopBlockReason(remoteStarted.copy(positionUpdatedAtEpochSeconds = now - 900L))!!.contains("свежей GPS-точки"))
        assertTrue(StarLineCommandSafety.stopBlockReason(remoteStarted.copy(engineRunning = false, remoteStartActive = false))!!.contains("не подтвердил"))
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
