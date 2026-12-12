package com.carsmartlock.data.source.starline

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
    val webastoActive: Boolean? = null
)
enum class StarLineCommand { START_ENGINE, STOP_ENGINE, ARM_QUIET, DISARM_QUIET, SERVICE_MODE_ENABLE, SERVICE_MODE_DISABLE, HANDS_FREE_ENABLE, HANDS_FREE_DISABLE, WEBASTO_ENABLE, WEBASTO_DISABLE, UPDATE_POSITION, RESET_MOTOR_HOURS }
object StarLinePositionFreshness { fun currentMovement(state: StarLineState, now: Long): Boolean? = state.isMoving }
