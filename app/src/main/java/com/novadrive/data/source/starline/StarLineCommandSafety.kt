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

    fun stopBlockReason(state: StarLineState, requireFreshMovement: Boolean = true): String? = when {
        // A97 payloads used by this project often omit `online`. A successful
        // forced state read is the connectivity proof; only explicit offline
        // should block a command on this hardware profile.
        state.isOnline == false -> "Остановка заблокирована: StarLine сообщил, что блок не в сети."
        requireFreshMovement && state.isMoving != false -> "Остановка заблокирована: нет подтверждения, что автомобиль стоит."
        state.engineRunning != true -> "Остановка заблокирована: работа двигателя не подтверждена."
        state.remoteStartActive != true ->
            "Останавливать можно только подтверждённый дистанционный запуск двигателя."
        else -> null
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
