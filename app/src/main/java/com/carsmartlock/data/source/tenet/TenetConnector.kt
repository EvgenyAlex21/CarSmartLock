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






interface TenetPendingCommandStore {
    /** Returns true when an earlier IOV command may still have an unknown outcome. */
    fun hasPendingCommand(): Boolean
    /** Must be durable before a remote command is sent. */
    fun markPendingCommand()
    /** Clears the durable guard only after a confirmed result or explicit manual review. */
    fun clearPendingCommand()
}

class InMemoryTenetPendingCommandStore(initiallyPending: Boolean = false) : TenetPendingCommandStore {
    @Volatile private var pending = initiallyPending
    override fun hasPendingCommand(): Boolean = pending
    override fun markPendingCommand() { pending = true }
    override fun clearPendingCommand() { pending = false }
}

class TenetConnector(
    private val sdk: TenetIovSdkPort? = null,
    private val accountAndVehicleVerified: Boolean = false,
    private val userDataConsentGranted: Boolean = false,
    private val expectedVin: String? = null,
    private val pendingCommandStore: TenetPendingCommandStore = InMemoryTenetPendingCommandStore()
) : VehicleConnector {
    override val source = VehicleSource.TENET

    /** VIN used to scope local, non-live climate command preferences to one vehicle. */
    val targetVin: String? get() = expectedVin

    override val connectionInfo: ConnectionInfo
        get() = when {
            !userDataConsentGranted && accountAndVehicleVerified -> ConnectionInfo(
                source = source,
                status = ConnectionStatus.SDK_REQUIRED,
                displayName = "TENET IOV",
                detail = "Сначала ознакомься с составом обрабатываемых данных и отдельно разреши телематику TENET IOV."
            )
            !userDataConsentGranted -> ConnectionInfo(
                source = source,
                status = ConnectionStatus.NOT_CONFIGURED,
                displayName = "TENET IOV",
                detail = "Требуется отдельное согласие на обработку телематических данных."
            )
            accountAndVehicleVerified && sdk?.isInitialized == true && hasMatchingVin(sdk) -> ConnectionInfo(
                source = source,
                status = ConnectionStatus.CONNECTED,
                displayName = "TENET IOV",
                detail = "IOV-сессия CarSmartLock активна для выбранного VIN"
            )
            sdk?.isInitialized == true && !accountAndVehicleVerified -> ConnectionInfo(
                source = source,
                status = ConnectionStatus.SDK_REQUIRED,
                displayName = "TENET IOV",
                detail = "Сначала авторизуй аккаунт TENET и подтверди автомобиль в гараже. Данные и команды пока заблокированы."
            )
            sdk?.isInitialized == true -> ConnectionInfo(
                source = source,
                status = ConnectionStatus.SDK_REQUIRED,
                displayName = "TENET IOV",
                detail = "IOV SDK должен подтвердить VIN своей сессии. Данные и команды заблокированы до совпадения VIN."
            )
            accountAndVehicleVerified -> ConnectionInfo(
                source = source,
                status = ConnectionStatus.SDK_REQUIRED,
                displayName = "TENET IOV",
                detail = "Для подключения телематики нужен разрешённый IOV SDK-адаптер и активная IOV-сессия"
            )
            else -> ConnectionInfo(
                source = source,
                status = ConnectionStatus.NOT_CONFIGURED,
                displayName = "TENET IOV",
                detail = "Статус IOV-активации не подтверждён"
            )
        }

    override val isReady: Boolean
        get() = userDataConsentGranted && accountAndVehicleVerified &&
            sdk?.let { it.isInitialized && hasMatchingVin(it) } == true

    private val commandInFlight = AtomicBoolean(false)

    @Volatile
    private var latestState: TenetIovVehicleState? = null






    @Volatile
    private var unresolvedAction: TenetIovAction? = null

    /** A restored guard has no in-memory action; it remains blocked until manual review. */
    @Volatile
    private var restoredPendingCommand: Boolean = runCatching {
        pendingCommandStore.hasPendingCommand()
    }.getOrElse { true }

    suspend fun initialize(session: TenetIovSessionMaterial): String {
        if (!userDataConsentGranted) {
            throw ConnectorNotReadyException("Сначала дай отдельное согласие на обработку телематических данных TENET IOV.")
        }
        val port = sdk ?: throw ConnectorNotReadyException("Разрешённый TENET IOV SDK-адаптер не установлен.")
        if (!accountAndVehicleVerified) {
            throw ConnectorNotReadyException("Сначала авторизуй аккаунт TENET и подтверди автомобиль в гараже.")
        }
        val expected = expectedVin?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
            ?: throw ConnectorNotReadyException("Сначала проверь VIN автомобиля в гараже TENET.")
        if (session.vin.trim().uppercase() != expected) {
            throw ConnectorNotReadyException("VIN передаваемой IOV-сессии не совпадает с выбранным автомобилем.")
        }
        val taskId = port.initialize(session)
        if (!port.isInitialized || !hasMatchingVin(port)) {
            runCatching { port.logout() }
            throw ConnectorNotReadyException("IOV SDK не подтвердил активную сессию для выбранного VIN.")
        }
        return taskId
    }

    suspend fun refreshIovState(): TenetIovVehicleState {
        val state = requireSdk().getVehicleState()
        validateObservedVin(state)
        acceptObservedState(state)
        return state
    }

    override suspend fun refresh(): VehicleSnapshot = refreshIovState().toVehicleSnapshot()

    override fun supports(command: VehicleCommand): Boolean =
        command.toTenetAction()?.let(::supports) == true

    /** Capability check for parameterized IOV actions such as climate and seat settings. */
    fun supports(action: TenetIovAction): Boolean {
        val port = sdk?.takeIf { isReady } ?: return false
        return runCatching { port.supports(action) }.getOrDefault(false)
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
            val port = sdk?.takeIf { isReady } ?: return CommandExecution.Rejected(
                reason = "IOV SDK не подтвердил активную сессию именно для выбранного VIN. Команда не отправлена.",
                source = source
            )
            val capabilityConfirmed = supports(action)
            if (!capabilityConfirmed) {
                return CommandExecution.Rejected(
                    reason = "TENET IOV не подтвердил поддержку этой команды для выбранного автомобиля и аккаунта. Ничего не отправлено.",
                    source = source
                )
            }

            val before = try {
                port.getVehicleState().also(::validateObservedVin).also(::acceptObservedState)
            } catch (failure: Exception) {
                return CommandExecution.Rejected(
                    reason = "Не удалось получить свежее состояние IOV; команда не отправлена. ${safeError(failure)}",
                    source = source
                )
            }

            before.safetyBlockReason(action)?.let { reason ->
                return CommandExecution.Rejected(reason = reason, source = source)
            }

            if (hasUnresolvedCommand) {
                val pendingLabel = unresolvedAction?.javaClass?.simpleName ?: "предыдущая команда"
                return CommandExecution.Rejected(
                    reason = "${pendingLabel}: результат предыдущей команды IOV ещё не подтверждён. Повторная отправка заблокирована до свежего подтверждения или ручной проверки.",
                    source = source
                )
            }

            if (before.requiresStateConfirmation(action) && before.confirmsTarget(action) == true) {
                return CommandExecution.Rejected(
                    reason = "Автомобиль уже находится в запрошенном состоянии. Повторная команда не отправлена.",
                    source = source
                )
            }

            // Persist before the network call: process death after server acceptance must not
            // make a second tap capable of duplicating a remote action.
            try {
                pendingCommandStore.markPendingCommand()
                restoredPendingCommand = true
                unresolvedAction = action
            } catch (failure: Exception) {
                return CommandExecution.Rejected(
                    reason = "Не удалось безопасно сохранить защиту от повторной команды. Запрос не отправлен.",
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
            try {
                result.vehicleState?.let { state ->
                    validateObservedVin(state)
                    acceptObservedState(state)
                }
            } catch (_: Exception) {
                unresolvedAction = action
                return CommandExecution.Rejected(
                    reason = "Результат IOV содержит состояние другого автомобиля. Результат команды неясен; не повторяй её и проверь машину вручную.",
                    source = source
                )
            }

            val commandStateConfirmed = result.vehicleState?.let { state ->
                isFreshObservation(state) && state.confirmsTarget(action) == true && !hasUnresolvedCommand
            } == true
            if (commandStateConfirmed) {
                return CommandExecution.Accepted(
                    source = source,
                    commandId = result.commandId,
                    message = "Команда выполнена и подтверждена свежим состоянием TENET IOV.",
                    confirmed = true
                )
            }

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
                !result.confirmed -> {
                    if (result.stage in setOf(
                            TenetCommandStage.CHECKFAIL,
                            TenetCommandStage.SYNCFAIL,
                            TenetCommandStage.FIRSTASYNCFAIL,
                            TenetCommandStage.SECONDASYNCFAIL
                        ) && !clearPendingGuard()
                    ) {
                        unresolvedAction = action
                        CommandExecution.Rejected(
                            reason = "IOV вернул отказ (${result.stage}), но не удалось снять локальную защиту от повтора. Проверь автомобиль вручную.",
                            source = source
                        )
                    } else {
                        if (result.stage in setOf(
                                TenetCommandStage.CHECKFAIL,
                                TenetCommandStage.SYNCFAIL,
                                TenetCommandStage.FIRSTASYNCFAIL,
                                TenetCommandStage.SECONDASYNCFAIL
                            )) unresolvedAction = null
                        CommandExecution.Rejected(
                            reason = "IOV не подтвердил выполнение (${result.stage}). ${result.reasons.joinToString { it.code }}",
                            source = source
                        )
                    }
                }
                !before.requiresStateConfirmation(action) -> {
                    val receiptConfirmed = clearPendingGuard()
                    CommandExecution.Accepted(
                        source = source,
                        commandId = result.commandId,
                        message = if (receiptConfirmed) {
                            "IOV подтвердил выполнение команды (${result.stage})."
                        } else {
                            unresolvedAction = action
                            "IOV подтвердил этап команды (${result.stage}), но локальная защита от повтора не снята. Проверь автомобиль вручную."
                        },
                        confirmed = receiptConfirmed
                    )
                }
                else -> {


                    val after = try {
                        port.getVehicleState().also(::validateObservedVin).also(::acceptObservedState)
                    } catch (_: Exception) {
                        null
                    }
                    val stateConfirmed = after?.let { isFreshObservation(it) && it.confirmsTarget(action) == true } == true
                    if (stateConfirmed && clearPendingGuard()) {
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
            runCatching { validateObservedVin(state) }.onSuccess {
                acceptObservedState(state)
                listener(state)
            }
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





    val hasUnresolvedCommand: Boolean
        get() = unresolvedAction != null || restoredPendingCommand

    fun acknowledgeUnresolvedAfterManualReview(): Boolean {
        val pending = unresolvedAction
        val observed = latestState
        if (pending != null && observed?.requiresStateConfirmation(pending) == true &&
            observed.confirmsTarget(pending) == false && isFreshObservation(observed)
        ) return false
        return clearPendingGuard()
    }

    private fun clearPendingGuard(): Boolean = try {
        pendingCommandStore.clearPendingCommand()
        unresolvedAction = null
        restoredPendingCommand = false
        true
    } catch (_: Exception) {
        restoredPendingCommand = true
        false
    }

    private fun isFreshObservation(state: TenetIovVehicleState): Boolean {
        val ageSeconds = java.time.Instant.now().epochSecond - state.observedAt.epochSecond
        return ageSeconds in 0..300
    }

    private fun validateObservedVin(state: TenetIovVehicleState) {
        val expected = expectedVin?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
            ?: throw ConnectorNotReadyException("Не выбран VIN автомобиля TENET. Данные IOV заблокированы.")
        val actual = state.vin?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        if (actual != null && actual != expected) {
            throw ConnectorNotReadyException("IOV вернул состояние другого VIN. Данные и команды заблокированы.")
        }
    }

    private fun acceptObservedState(state: TenetIovVehicleState) {
        latestState = state
        unresolvedAction?.let { action ->
            if (isFreshObservation(state) && state.confirmsTarget(action) == true) {
                clearPendingGuard()
            }
        }
    }

    private fun TenetIovVehicleState.safetyBlockReason(action: TenetIovAction): String? {
        val ageSeconds = java.time.Instant.now().epochSecond - observedAt.epochSecond
        if (isOnline != true) return "Команда TENET IOV заблокирована: онлайн-состояние автомобиля не подтверждено."
        if (ageSeconds !in 0..300) return "Команда TENET IOV заблокирована: нет свежего состояния автомобиля (не старше 5 минут)."
        if (action !is TenetIovAction.StartEngine && action != TenetIovAction.StopEngine) return null

        return when {
            speedRaw == null || !speedRaw.isFinite() || speedRaw < 0.0 -> "Команда двигателя заблокирована: скорость автомобиля неизвестна или некорректна. Обнови состояние и проверь, что автомобиль стоит."
            speedRaw > 0.5 -> "Команда двигателя заблокирована: автомобиль движется."
            action is TenetIovAction.StartEngine && engineState != false ->
                "Запуск заблокирован: TENET IOV не подтвердил, что двигатель остановлен."
            action == TenetIovAction.StopEngine && engineState != true ->
                "Остановка заблокирована: TENET IOV не подтвердил работающий двигатель."
            action is TenetIovAction.StartEngine && listOf(
                frontLeftDoorOpen, frontRightDoorOpen, rearLeftDoorOpen, rearRightDoorOpen, hoodOpen, trunkDoorOpen
            ).any { it != false } -> "Запуск заблокирован: не подтверждено, что двери, капот и багажник закрыты."
            else -> null
        }
    }

    private fun safeError(failure: Exception): String =
        failure.message?.take(160)?.replace(Regex("(?i)(token|vin|accountId|taskId)\\s*[:=]\\s*[^,; ]+"), "$1=[REDACTED]")
            ?: failure::class.java.simpleName

    private fun requireSdk(): TenetIovSdkPort = sdk?.takeIf { isReady }
        ?: throw ConnectorNotReadyException(
            when {
                !accountAndVehicleVerified -> "Сначала авторизуй аккаунт TENET и подтверди автомобиль в гараже."
                sdk?.isInitialized != true -> "Разрешённый TENET IOV SDK-адаптер не подключён или сессия не активна. Команда не отправлена."
                expectedVin.isNullOrBlank() -> "Не выбран проверенный VIN автомобиля TENET. Данные и команды IOV заблокированы."
                else -> "VIN IOV-сессии не совпадает с выбранным автомобилем. Данные и команды заблокированы."
            }
        )

    private fun hasMatchingVin(port: TenetIovSdkPort): Boolean {
        val expected = expectedVin?.trim()?.uppercase()?.takeIf { it.isNotBlank() } ?: return false
        val actual = runCatching { port.activeVin?.trim()?.uppercase()?.takeIf { it.isNotBlank() } }.getOrNull()
            ?: return false
        return expected == actual
    }

    private fun VehicleCommand.toTenetAction(): TenetIovAction? = when (this) {
        VehicleCommand.START_ENGINE -> TenetIovAction.StartEngine()
        VehicleCommand.STOP_ENGINE -> TenetIovAction.StopEngine
        VehicleCommand.LOCK_DOORS -> TenetIovAction.LockDoors
        VehicleCommand.UNLOCK_DOORS -> TenetIovAction.UnlockDoors
        VehicleCommand.OPEN_TRUNK -> TenetIovAction.OpenPowerTrunkDoor
        VehicleCommand.HORN_AND_LIGHTS -> TenetIovAction.HornAndBlink
        VehicleCommand.ARM_SECURITY -> TenetIovAction.EnableAntiTheft
        VehicleCommand.DISARM_SECURITY -> TenetIovAction.DisableAntiTheft
        VehicleCommand.START_CLIMATE,
        VehicleCommand.STOP_CLIMATE -> null
    }
}
