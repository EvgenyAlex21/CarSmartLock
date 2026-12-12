package com.novadrive.domain

import com.novadrive.data.model.CommandExecution
import com.novadrive.data.model.ConnectionInfo
import com.novadrive.data.model.ConnectionStatus
import com.novadrive.data.model.VehicleCommand
import com.novadrive.data.model.VehicleSnapshot
import com.novadrive.data.model.VehicleSource
import com.novadrive.data.source.VehicleConnector
import org.junit.Assert.assertEquals
import org.junit.Test

class VehicleCommandRouterTest {
    private class StubConnector(
        override val source: VehicleSource,
        override val isReady: Boolean
    ) : VehicleConnector {
        override val connectionInfo = ConnectionInfo(source, ConnectionStatus.NOT_CONFIGURED, source.name)
        override suspend fun refresh() = VehicleSnapshot()
        override suspend fun execute(command: VehicleCommand) = CommandExecution.Accepted(source)
    }

    @Test
    fun securityCommandsAlwaysUseStarLine() {
        val router = VehicleCommandRouter(
            StubConnector(VehicleSource.TENET, true),
            StubConnector(VehicleSource.STARLINE, true)
        )
        assertEquals(VehicleSource.STARLINE, router.preferredSource(VehicleCommand.ARM_SECURITY))
        assertEquals(VehicleSource.STARLINE, router.preferredSource(VehicleCommand.DISARM_SECURITY))
    }

    @Test
    fun engineCommandsUseStarLineUntilTenetIovIsOfficiallyConnected() {
        val router = VehicleCommandRouter(
            StubConnector(VehicleSource.TENET, false),
            StubConnector(VehicleSource.STARLINE, true)
        )
        assertEquals(VehicleSource.STARLINE, router.preferredSource(VehicleCommand.START_ENGINE))
        assertEquals(VehicleSource.STARLINE, router.preferredSource(VehicleCommand.STOP_ENGINE))
    }
}
