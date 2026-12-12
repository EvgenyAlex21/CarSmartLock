package com.carsmartlock.data.source.tenet

import com.carsmartlock.data.model.CommandExecution
import com.carsmartlock.data.model.ConnectionInfo
import com.carsmartlock.data.model.ConnectionStatus
import com.carsmartlock.data.model.VehicleCommand
import com.carsmartlock.data.model.VehicleSnapshot
import com.carsmartlock.data.model.VehicleSource
import com.carsmartlock.data.source.ConnectorNotReadyException
import com.carsmartlock.data.source.VehicleConnector
import java.util.concurrent.atomic.AtomicBoolean

   
                                                                                           
                                                                             
                                                                                                 
   
class TenetConnector(
    private val sdk: TenetIovSdkPort? = null,
    private val activationConfirmedInOfficialApp: Boolean = true
) : VehicleConnector {
    override val source = VehicleSource.TENET

    override val connectionInfo: ConnectionInfo
        get() = when {
            sdk?.isInitialized == true -> ConnectionInfo(
                source = source,
                status = ConnectionStatus.CONNECTED,
                displayName = "TENET IOV",
                detail = "IOV-сессия CarSmartLock активна через SDK"
            )
            activationConfirmedInOfficialApp -> ConnectionInfo(
                source = source,
                status = ConnectionStatus.SDK_REQUIRED,
                displayName = "TENET IOV",
                detail = "IOV активирован в официальном TENET; CarSmartLock ожидает разрешённый SDK"
            )
            else -> ConnectionInfo(
                source = source,
                status = ConnectionStatus.NOT_CONFIGURED,
                displayName = "TENET IOV",
                detail = "Статус IOV-активации не подтверждён"
            )
        }

    override val isReady: Boolean
        get() = sdk?.isInitialized == true

    private val commandInFlight = AtomicBoolean(false)

    @Volatile
    private var latestState: TenetIovVehicleState? = null

       
                                                                                          
                                                                                         
                                                                                         
       
    @Volatile
    private var unresolvedAction: TenetIovAction? = null

    suspend fun initialize(session: TenetIovSessionMaterial): String = requireSdk().initialize(session)

    override suspend fun refresh(): VehicleSnapshot {
        val state = requireSdk().getVehicleState()
        acceptObservedState(state)
        return state.toVehicleSnapshot()
    }

    override suspend fun execute(command: VehicleCommand): CommandExecution {
        val action = command.toTenetAction() ?: return CommandExecution.Rejected(
            reason = "Для этой операции нужны явные параметры IOV. Ничего не отправлено.",
            source = source
        )
        return executeAction(action)
    }

    suspend fun executeAction(action: TenetIovAction): CommandExecution {
        if (!commandInFlight.compareAndSet(false, true)) {
            return CommandExecution.Rejected(
                reason = "Другая команда IOV уже выполняется. Дождись её результата.",
                source = source
            )
        }
        try {
            val port = sdk?.takeIf { it.isInitialized } ?: return CommandExecution.Rejected(
                reason = "IOV активирован в официальном TENET, но разрешённый SDK CarSmartLock ещё не подключён. Команда не отправлена.",
                source = source
            )

                                                                                              
            val before = try {
                port.getVehicleState().also(::acceptObservedState)
            } catch (failure: Exception) {
                return CommandExecution.Rejected(
                    reason = "Не удалось получить свежее состояние IOV; команда не отправлена. ${safeError(failure)}",
                    source = source
                )
            }

            unresolvedAction?.let { pending ->
                return CommandExecution.Rejected(
                    reason = "Предыдущая команда IOV (${pending.javaClass.simpleName}) ещё не подтверждена состоянием автомобиля. Повторная отправка заблокирована.",
                    source = source
                )
            }

            if (before.requiresStateConfirmation(action) && before.confirmsTarget(action) == true) {
                return CommandExecution.Rejected(
                    reason = "Автомобиль уже находится в запрошенном состоянии. Повторная команда не отправлена.",
                    source = source
                )
            }

            val result = try {
                port.execute(action)
            } catch (failure: Exception) {
                unresolvedAction = action
                return CommandExecution.Rejected(
                    reason = "Не удалось получить итог ответа IOV; команда могла быть отправлена. Не повторяй её, сначала обнови состояние. ${safeError(failure)}",
                    source = source
                )
            }
            result.vehicleState?.let(::acceptObservedState)

            return when {
                result.stage == TenetCommandStage.FIRSTASYNCSUCCESS -> {
                    unresolvedAction = action
                    CommandExecution.Accepted(
                        source = source,
                        commandId = result.commandId,
                        message = "Промежуточный этап IOV завершён (${result.stage}); итоговое состояние ещё не подтверждено. Повторная отправка заблокирована.",
                        confirmed = false
                    )
                }
                result.stage.isAmbiguous -> {
                    unresolvedAction = action
                    CommandExecution.Rejected(
                        reason = "Результат IOV неоднозначен (${result.stage}); команда могла выполниться. Не отправляй её повторно, сначала обнови состояние.",
                        source = source
                    )
                }
                !result.confirmed -> CommandExecution.Rejected(
                    reason = "IOV не подтвердил выполнение (${result.stage}). ${result.reasons.joinToString { it.code }}",
                    source = source
                )
                !before.requiresStateConfirmation(action) -> {
                                                                                         
                                                                                            
                                                                                            
                    unresolvedAction = action
                    CommandExecution.Accepted(
                        source = source,
                        commandId = result.commandId,
                        message = "Этап IOV завершён (${result.stage}), но отдельного устойчивого поля VehicleState нет. Повторная отправка заблокирована до ручной проверки.",
                        confirmed = false
                    )
                }
                else -> {
                                                                                          
                                                                                        
                    val after = try {
                        port.getVehicleState().also(::acceptObservedState)
                    } catch (_: Exception) {
                        null
                    }
                    val stateConfirmed = after?.confirmsTarget(action) == true
                    if (stateConfirmed) {
                        unresolvedAction = null
                        CommandExecution.Accepted(
                            source = source,
                            commandId = result.commandId,
                            message = "Команда выполнена и подтверждена свежим состоянием TENET IOV.",
                            confirmed = true
                        )
                    } else {
                        unresolvedAction = action
                        CommandExecution.Accepted(
                            source = source,
                            commandId = result.commandId,
                            message = "IOV завершил этап команды (${result.stage}), но целевое состояние пока не подтверждено свежим чтением. Повторная отправка заблокирована.",
                            confirmed = false
                        )
                    }
                }
            }
        } finally {
            commandInFlight.set(false)
        }
    }

    fun listenToStateUpdates(listener: (TenetIovVehicleState) -> Unit): AutoCloseable =
        requireSdk().listenToStateUpdates { state ->
            acceptObservedState(state)
            listener(state)
        }

    fun updateToken(token: TenetSecret) = requireSdk().setNewToken(token)

    fun updateTaskId(taskId: String): Boolean {
        require(taskId.isNotBlank()) { "taskId must not be blank." }
        return requireSdk().setNewTaskId(taskId)
    }

    fun logout() {
        sdk?.removeAllStateListeners()
        sdk?.logout()
        latestState = null
        unresolvedAction = null
    }

       
                                                                                              
                                                                                           
       
    fun acknowledgeUnresolvedAfterManualReview(): Boolean {
        val pending = unresolvedAction ?: return false
        val observed = latestState
        if (observed?.requiresStateConfirmation(pending) == true && observed.confirmsTarget(pending) == false) {
                                                                                     
                                                                                           
            return false
        }
        unresolvedAction = null
        return true
    }

    private fun acceptObservedState(state: TenetIovVehicleState) {
        latestState = state
        unresolvedAction?.let { action ->
            if (state.confirmsTarget(action) == true) unresolvedAction = null
        }
    }

    private fun safeError(failure: Exception): String =
        failure.message?.take(160)?.replace(Regex("(?i)(token|vin|accountId|taskId)\\s*[:=]\\s*[^,; ]+"), "$1=[REDACTED]")
            ?: failure::class.java.simpleName

    private fun requireSdk(): TenetIovSdkPort = sdk?.takeIf { it.isInitialized }
        ?: throw ConnectorNotReadyException(
            "IOV уже активирован в официальном TENET, но CarSmartLock пока не подключён к разрешённому IOV SDK. Команда не отправлена."
        )

    private fun VehicleCommand.toTenetAction(): TenetIovAction? = when (this) {
        VehicleCommand.START_ENGINE -> TenetIovAction.StartEngine()
        VehicleCommand.STOP_ENGINE -> TenetIovAction.StopEngine
        VehicleCommand.LOCK_DOORS -> TenetIovAction.LockDoors
        VehicleCommand.UNLOCK_DOORS -> TenetIovAction.UnlockDoors
        VehicleCommand.OPEN_TRUNK -> null                                                                     
        VehicleCommand.HORN_AND_LIGHTS -> TenetIovAction.HornAndBlink
        VehicleCommand.ARM_SECURITY -> TenetIovAction.EnableAntiTheft
        VehicleCommand.DISARM_SECURITY -> TenetIovAction.DisableAntiTheft
        VehicleCommand.START_CLIMATE,
        VehicleCommand.STOP_CLIMATE -> null                                                           
    }
}
