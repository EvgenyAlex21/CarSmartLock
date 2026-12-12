package com.carsmartlock.data.source.starline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StarLineActionCommandTest {
    @Test
    fun allActionCommandsRequireTheirExactDeviceAlias() {
        val cases = listOf(
            StarLineCommand.HORN_AND_LIGHTS to "poke",
            StarLineCommand.UPDATE_POSITION to "update_position",
            StarLineCommand.SERVICE_MODE_ENABLE to "valet",
            StarLineCommand.SERVICE_MODE_DISABLE to "valet",
            StarLineCommand.HANDS_FREE_ENABLE to "hfree",
            StarLineCommand.HANDS_FREE_DISABLE to "hfree",
            StarLineCommand.DISARM_TRUNK to "disarm_trunk",
            StarLineCommand.PANIC to "panic",
            StarLineCommand.GET_SIM_BALANCE to "getbalance"
        )
        cases.forEach { (command, alias) ->
            assertEquals(alias, StarLineCommandProtocol.requiredAlias(command))
            assertNull(StarLineCommandProtocol.resolveActionCommand(command, emptySet()))
            assertEquals(
                alias,
                StarLineCommandProtocol.resolveActionCommand(command, setOf(alias))?.type
            )
        }
    }

    @Test
    fun serviceModeAndHandsFreeUseExplicitOnOffValues() {
        assertEquals(
            StarLineWireCommand("valet", "valet", 1),
            StarLineCommandProtocol.resolveActionCommand(StarLineCommand.SERVICE_MODE_ENABLE, setOf("valet"))
        )
        assertEquals(
            StarLineWireCommand("valet", "valet", 0),
            StarLineCommandProtocol.resolveActionCommand(StarLineCommand.SERVICE_MODE_DISABLE, setOf("valet"))
        )
        assertEquals(
            StarLineWireCommand("hfree", "hfree", 1),
            StarLineCommandProtocol.resolveActionCommand(StarLineCommand.HANDS_FREE_ENABLE, setOf("hfree"))
        )
        assertEquals(
            StarLineWireCommand("hfree", "hfree", 0),
            StarLineCommandProtocol.resolveActionCommand(StarLineCommand.HANDS_FREE_DISABLE, setOf("hfree"))
        )
    }

    @Test
    fun quietCommandsAndSimpleActionsUseTheExpectedWireNames() {
        assertEquals(
            StarLineWireCommand("arm_start_quiet", "arm_start_quiet", 1),
            StarLineCommandProtocol.resolveActionCommand(StarLineCommand.ARM_QUIET, setOf("arm_start_quiet"))
        )
        assertEquals(
            StarLineWireCommand("arm_stop_quiet", "arm_stop_quiet", 1),
            StarLineCommandProtocol.resolveActionCommand(StarLineCommand.DISARM_QUIET, setOf("arm_stop_quiet"))
        )
        assertEquals(
            StarLineWireCommand("update_position", "update_position", 1),
            StarLineCommandProtocol.resolveActionCommand(StarLineCommand.UPDATE_POSITION, setOf("update_position"))
        )
        assertEquals(
            StarLineWireCommand("getbalance", "getbalance", 1),
            StarLineCommandProtocol.resolveActionCommand(StarLineCommand.GET_SIM_BALANCE, setOf("getbalance"))
        )
    }

    @Test
    fun combinedQuietAliasUsesExplicitOnOffValues() {
        assertEquals("arm_start_quiet или arm_quiet", StarLineCommandProtocol.requiredAlias(StarLineCommand.ARM_QUIET))
        assertEquals("arm_stop_quiet или arm_quiet", StarLineCommandProtocol.requiredAlias(StarLineCommand.DISARM_QUIET))
        assertEquals(
            StarLineWireCommand("arm_quiet", "arm_quiet", 1),
            StarLineCommandProtocol.resolveActionCommand(StarLineCommand.ARM_QUIET, setOf("arm_quiet"))
        )
        assertEquals(
            StarLineWireCommand("arm_quiet", "arm_quiet", 0),
            StarLineCommandProtocol.resolveActionCommand(StarLineCommand.DISARM_QUIET, setOf("arm_quiet"))
        )
    }
}
