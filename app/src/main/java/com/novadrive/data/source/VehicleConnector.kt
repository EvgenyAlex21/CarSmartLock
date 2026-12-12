package com.novadrive.data.source

import com.novadrive.data.model.CommandExecution
import com.novadrive.data.model.ConnectionInfo
import com.novadrive.data.model.VehicleCommand
import com.novadrive.data.model.VehicleSnapshot
import com.novadrive.data.model.VehicleSource

interface VehicleConnector {
    val source: VehicleSource
    val connectionInfo: ConnectionInfo
    val isReady: Boolean

    suspend fun refresh(): VehicleSnapshot
    suspend fun execute(command: VehicleCommand): CommandExecution
}

class ConnectorNotReadyException(message: String) : IllegalStateException(message)
