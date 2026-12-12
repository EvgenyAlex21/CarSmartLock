package com.novadrive.data.source.tenet

import com.novadrive.data.model.CommandExecution
import com.novadrive.data.model.ConnectionInfo
import com.novadrive.data.model.ConnectionStatus
import com.novadrive.data.model.VehicleCommand
import com.novadrive.data.model.VehicleSnapshot
import com.novadrive.data.model.VehicleSource
import com.novadrive.data.source.ConnectorNotReadyException
import com.novadrive.data.source.VehicleConnector

/**
 * Adapter boundary for the official TENET/Chery IOV telematics SDK.
 *
 * The decompiled TENET 2.0.1 package contains the native IOVTelematics bridge,
 * but the distributable SDK, integration contract and permission to reuse it
 * have not yet been supplied. This adapter intentionally does not load or
 * imitate the decompiled library.
 */
class TenetConnector : VehicleConnector {
    override val source = VehicleSource.TENET

    override val connectionInfo = ConnectionInfo(
        source = source,
        status = ConnectionStatus.NOT_CONFIGURED,
        displayName = "TENET IOV",
        detail = "Ожидается официальный IOV SDK/API"
    )

    override val isReady: Boolean = false

    override suspend fun refresh(): VehicleSnapshot =
        throw ConnectorNotReadyException(
            "Для TENET требуется официальный доступ к IOV SDK/API."
        )

    override suspend fun execute(command: VehicleCommand): CommandExecution =
        CommandExecution.Rejected(
            reason = "Команды TENET заблокированы до настройки официального IOV-подключения.",
            source = source
        )
}
