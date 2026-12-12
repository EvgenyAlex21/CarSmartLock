package com.carsmartlock.data.source.starline

   
                                                                                        
                                                                                      
                                                                                            
                                                                                             
   
object StarLineCommandSafety {
    fun startBlockReason(state: StarLineState): String? = when {
        state.isOnline == false -> "Запуск заблокирован: StarLine сообщил, что блок не в сети."
        state.isMoving == true -> "Запуск заблокирован: GPS показывает движение автомобиля."
        state.anyDoorOpen == true -> "Запуск заблокирован: открыта дверь автомобиля."
        state.hoodOpen == true -> "Запуск заблокирован: открыт капот."
        state.trunkOpen == true -> "Запуск заблокирован: открыт багажник."
        state.engineRunning == true -> "Запуск заблокирован: двигатель уже работает."
        state.remoteStartActive == true -> "Запуск заблокирован: дистанционный запуск уже активен."
        else -> null
    }

    fun stopBlockReason(state: StarLineState): String? {
                                                                             
                                                                             
                                                                           
                                                                             
                                                                          
        val engineActive = state.engineRunning == true || state.remoteStartActive == true
        val currentMovement = StarLinePositionFreshness.currentMovement(
            state,
            System.currentTimeMillis() / 1_000L
        )
        return when {
            state.isOnline == false -> "Остановка заблокирована: StarLine сообщил, что блок не в сети."
            !engineActive -> "Остановка заблокирована: StarLine не подтвердил работающий двигатель или активный дистанционный запуск."
            currentMovement == true -> "Остановка заблокирована: свежие GPS-данные StarLine показывают движение автомобиля."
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
        StarLineCommand.UPDATE_POSITION -> false                                                                 
        StarLineCommand.RESET_MOTOR_HOURS -> false                                                                  
        else -> false
    }
}
