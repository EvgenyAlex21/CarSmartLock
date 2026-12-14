package com.carsmartlock.data.source.starline

object StarLineCommandSafety {
    fun startBlockReason(state: StarLineState): String? = when {
        state.isOnline == false -> "Запуск заблокирован: StarLine сообщил, что блок не в сети."
        state.isMoving == true -> "Запуск заблокирован: автомобиль движется. Сначала безопасно остановись."
        state.engineRunning == true -> "Запуск заблокирован: двигатель уже работает."
        state.remoteStartActive == true -> "Запуск заблокирован: дистанционный запуск уже активен."
        else -> null
    }

    fun stopBlockReason(state: StarLineState): String? {
        val engineActive = state.engineRunning == true || state.remoteStartActive == true
        return when {
            state.isOnline == false -> "Остановка заблокирована: StarLine сообщил, что блок не в сети."
            state.isMoving == true -> "Остановка заблокирована: автомобиль движется. Сначала безопасно остановись."
            !engineActive -> "Остановка заблокирована: StarLine не подтвердил работающий двигатель или активный дистанционный запуск."
            else -> null
        }
    }

    fun armQuietBlockReason(state: StarLineState): String? = when {
        state.isOnline == false -> "Тихая постановка заблокирована: StarLine сообщил, что блок не в сети."
        state.isArmed == true -> "Охрана уже включена."
        state.anyDoorOpen == true || state.hoodOpen == true || state.trunkOpen == true ->
            "Тихая постановка заблокирована: закрой двери, капот и багажник."
        else -> null
    }

    fun disarmQuietBlockReason(state: StarLineState): String? = when {
        state.isOnline == false -> "Тихое снятие заблокировано: StarLine сообщил, что блок не в сети."
        state.isArmed == false -> "Охрана уже выключена."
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
        StarLineCommand.UPDATE_POSITION -> false
        StarLineCommand.RESET_MOTOR_HOURS -> false
        else -> false
    }
}
