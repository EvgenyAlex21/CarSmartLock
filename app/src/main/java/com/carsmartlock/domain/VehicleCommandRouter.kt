package com.carsmartlock.domain

import com.carsmartlock.data.model.CommandExecution
import com.carsmartlock.data.model.VehicleCommand
import com.carsmartlock.data.model.VehicleSource
import com.carsmartlock.data.source.VehicleConnector

/**
 * Sends a command through exactly one provider. It does not silently retry
 * through the other provider after a timeout: doing so could execute the same
 * physical action twice (for example, two remote-start requests).
 */
class VehicleCommandRouter(
    private val tenet: VehicleConnector,
    private val starLine: VehicleConnector,
    private val engineCommandSource: VehicleSource = VehicleSource.STARLINE
) {
    fun preferredSource(command: VehicleCommand): VehicleSource = when (command) {
        VehicleCommand.ARM_SECURITY,
        VehicleCommand.DISARM_SECURITY,
        VehicleCommand.HORN_AND_LIGHTS -> VehicleSource.STARLINE

        VehicleCommand.START_ENGINE,
        VehicleCommand.STOP_ENGINE -> engineCommandSource

        VehicleCommand.LOCK_DOORS,
        VehicleCommand.UNLOCK_DOORS,
        VehicleCommand.OPEN_TRUNK,
        VehicleCommand.START_CLIMATE,
        VehicleCommand.STOP_CLIMATE -> VehicleSource.TENET
    }

    suspend fun execute(command: VehicleCommand): CommandExecution {
        val source = preferredSource(command)
        val connector = if (source == VehicleSource.TENET) tenet else starLine
        if (!connector.isReady) {
            return CommandExecution.Rejected(
                reason = "Подключение ${source.name} не настроено. Команда не отправлена.",
                source = source
            )
        }
        return connector.execute(command)
    }
}
