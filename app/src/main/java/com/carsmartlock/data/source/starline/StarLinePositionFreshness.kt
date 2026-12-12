package com.carsmartlock.data.source.starline

/**
 * A97 movement is carried in the GPS `position` object. The position timestamp
 * can lag behind the main state snapshot (for example, when a parked car has
 * not produced a new GPS fix). A position up to ten minutes old remains usable
 * for the location summary; commands still force a fresh safety read when stale.
 */
object StarLinePositionFreshness {
    const val MAX_AGE_SECONDS: Long = 600L

    fun isFresh(state: StarLineState, nowEpochSeconds: Long): Boolean {
        val timestamp = state.positionUpdatedAtEpochSeconds ?: return false
        val age = nowEpochSeconds - timestamp
        return age in 0..MAX_AGE_SECONDS
    }

    /**
     * StarLine's native Position model maps `s` to integer vehicle speed in km/h
     * and `is_move` to a separate movement flag. On A97 these can disagree at a
     * standstill (GPS/IMU movement flag may remain set while reported speed is 0).
     * For a fresh position, prefer the explicit numeric speed when present; a
     * positive speed is moving, zero is stationary. Fall back to is_move only
     * when speed was not supplied. Stale GPS never produces a current answer.
     */
    fun currentMovement(state: StarLineState, nowEpochSeconds: Long): Boolean? {
        if (!isFresh(state, nowEpochSeconds)) return null
        val speedKmh = state.positionSpeedRaw?.takeIf { it.isFinite() && it >= 0.0 }
        return when {
            speedKmh != null -> speedKmh > 0.0
            else -> state.isMoving
        }
    }

    fun hasMovementFlagSpeedConflict(state: StarLineState, nowEpochSeconds: Long): Boolean =
        isFresh(state, nowEpochSeconds) && state.isMoving == true &&
            state.positionSpeedRaw?.let { it.isFinite() && it == 0.0 } == true
}
