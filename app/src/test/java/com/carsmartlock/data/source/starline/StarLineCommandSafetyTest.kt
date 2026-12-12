package com.carsmartlock.data.source.starline

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class StarLineCommandSafetyTest {
    @Test
    fun missingOptionalTelemetryDoesNotBlockStart() {
        assertNull(StarLineCommandSafety.startBlockReason(StarLineState()))
    }

    @Test
    fun explicitlyUnsafeTelemetryStillBlocksStart() {
        assertNotNull(StarLineCommandSafety.startBlockReason(StarLineState(isMoving = true)))
        assertNotNull(StarLineCommandSafety.startBlockReason(StarLineState(anyDoorOpen = true)))
        assertNotNull(StarLineCommandSafety.startBlockReason(StarLineState(hoodOpen = true)))
        assertNotNull(StarLineCommandSafety.startBlockReason(StarLineState(trunkOpen = true)))
        assertNotNull(StarLineCommandSafety.startBlockReason(StarLineState(engineRunning = true)))
        assertNotNull(StarLineCommandSafety.startBlockReason(StarLineState(remoteStartActive = true)))
        assertNotNull(StarLineCommandSafety.startBlockReason(StarLineState(isOnline = false)))
    }

    @Test
    fun confirmedSafeTelemetryAllowsStart() {
        assertNull(
            StarLineCommandSafety.startBlockReason(
                StarLineState(
                    isOnline = true,
                    isMoving = false,
                    anyDoorOpen = false,
                    hoodOpen = false,
                    trunkOpen = false,
                    engineRunning = false,
                    remoteStartActive = false
                )
            )
        )
    }
}
