package com.carsmartlock.data.source.starline

enum class StarLineCommand {
    ARM, DISARM, ARM_QUIET, DISARM_QUIET, START_ENGINE, STOP_ENGINE,
    HORN_AND_LIGHTS, UPDATE_POSITION, SERVICE_MODE_ENABLE, SERVICE_MODE_DISABLE,
    HANDS_FREE_ENABLE, HANDS_FREE_DISABLE, DISARM_TRUNK, PANIC, CALL_DEVICE, RESET_MOTOR_HOURS, WEBASTO_ENABLE, WEBASTO_DISABLE, GET_SIM_BALANCE, GET_SIM_BALANCE_2
}

data class StarLineState(
    val isOnline: Boolean? = null,
    val isMoving: Boolean? = null,
    val anyDoorOpen: Boolean? = null,
    val hoodOpen: Boolean? = null,
    val trunkOpen: Boolean? = null,
    val engineRunning: Boolean? = null,
    val remoteStartActive: Boolean? = null,
    val isArmed: Boolean? = null,
    val valetMode: Boolean? = null,
    val handsFreeMode: Boolean? = null,
    val webastoActive: Boolean? = null,
    val motorHours: Double? = null,
    val positionUpdatedAtEpochSeconds: Long? = null,
    val positionSpeedRaw: Double? = null
)
