package com.carsmartlock.data.source

import com.carsmartlock.data.model.CommandExecution
import com.carsmartlock.data.model.ConnectionInfo
import com.carsmartlock.data.model.VehicleCommand
import com.carsmartlock.data.model.VehicleSnapshot
import com.carsmartlock.data.model.VehicleSource

interface VehicleConnector {
    val source: VehicleSource
    val connectionInfo: ConnectionInfo
    val isReady: Boolean

    /** True only when this provider confirms support for the requested command. */
    fun supports(command: VehicleCommand): Boolean = false

    suspend fun refresh(): VehicleSnapshot
    suspend fun execute(command: VehicleCommand): CommandExecution
}

class ConnectorNotReadyException(message: String) : IllegalStateException(message)
