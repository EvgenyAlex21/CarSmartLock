package com.novadrive.data.source.starline

/** Conservative preflight rules. Unknown safety telemetry fails closed; online=null is tolerated only after the caller has forced a fresh API read, because this A97 schema may omit the online field. */
object StarLineCommandSafety {
    fun startBlockReason(state: StarLineState, requireFreshMovement: Boolean = true): String? = when {
        state.isOnline == false -> "Запуск заблокирован: StarLine сообщил, что блок не в сети."
        requireFreshMovement && state.isMoving != false -> "Запуск заблокирован: нет подтверждения, что автомобиль стоит."
        state.anyDoorOpen != false -> "Запуск заблокирован: проверь состояние дверей."
        state.hoodOpen != false -> "Запуск заблокирован: проверь состояние капота."
        state.trunkOpen != false -> "Запуск заблокирован: проверь состояние багажника."
        state.engineRunning != false -> "Запуск заблокирован: двигатель уже работает или его состояние неизвестно."
        state.remoteStartActive == true -> "Запуск заблокирован: дистанционный запуск уже активен."
        else -> null
    }

    fun stopBlockReason(state: StarLineState): String? {
        // `run` and `r_start` are independent A97 fields. Either can confirm
        // that an engine/remote-start session is active. The user explicitly
        // requested STOP, so a local provenance marker must not disable it
        // after an app upgrade or lost local marker. Fresh GPS standstill is
        // the safety gate that prevents stopping the engine while moving.
        val engineActive = state.engineRunning == true || state.remoteStartActive == true
        val currentMovement = StarLinePositionFreshness.currentMovement(
            state,
            System.currentTimeMillis() / 1_000L
        )
        return when {
            state.isOnline == false -> "Остановка заблокирована: StarLine сообщил, что блок не в сети."
            !engineActive -> "Остановка заблокирована: A97 не подтвердил работающий двигатель или активный дистанционный запуск."
            currentMovement == true -> "Остановка заблокирована: свежие GPS-данные A97 показывают движение автомобиля."
            currentMovement != false -> "Остановка заблокирована: требуется свежая GPS-точка с подтверждением стоянки."
            else -> null
        }
    }

    fun armQuietBlockReason(state: StarLineState): String? = when {
        state.isOnline == false -> "Тихая постановка заблокирована: StarLine сообщил, что блок не в сети."
        state.isArmed != false -> "Для тихой постановки охрана должна быть выключена."
        state.isMoving != false -> "Тихая постановка заблокирована: нет подтверждения, что автомобиль стоит."
        state.anyDoorOpen != false || state.hoodOpen != false || state.trunkOpen != false ->
            "Тихая постановка заблокирована: проверь двери, капот и багажник."
        else -> null
    }

    fun disarmQuietBlockReason(state: StarLineState): String? = when {
        state.isOnline == false -> "Тихое снятие заблокировано: StarLine сообщил, что блок не в сети."
        state.isArmed != true -> "Охрана уже выключена или её состояние неизвестно."
        else -> null
    }

    fun isConfirmed(command: StarLineCommand, state: StarLineState): Boolean = when (command) {
        StarLineCommand.START_ENGINE -> state.remoteStartActive == true || state.engineRunning == true
        StarLineCommand.STOP_ENGINE -> state.engineRunning == false && state.remoteStartActive != true
        StarLineCommand.ARM_QUIET -> state.isArmed == true
        StarLineCommand.DISARM_QUIET -> state.isArmed == false
        StarLineCommand.SERVICE_MODE_ENABLE -> state.valetMode == true
        StarLineCommand.SERVICE_MODE_DISABLE -> state.valetMode == false
        StarLineCommand.HANDS_FREE_ENABLE -> state.handsFreeMode == true
        StarLineCommand.HANDS_FREE_DISABLE -> state.handsFreeMode == false
        StarLineCommand.WEBASTO_ENABLE -> state.webastoActive == true
        StarLineCommand.WEBASTO_DISABLE -> state.webastoActive == false
        StarLineCommand.UPDATE_POSITION -> false // Requires comparing before/after timestamps in the API client.
        StarLineCommand.RESET_MOTOR_HOURS -> false // Requires comparing the counter before/after in the API client.
        else -> false
    }
}
