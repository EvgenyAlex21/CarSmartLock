package com.carsmartlock.data.source.starline

   
                                                                               
                                                                             
                                                                               
                                                                                 
   
object StarLinePositionFreshness {
    const val MAX_AGE_SECONDS: Long = 600L

    fun isFresh(state: StarLineState, nowEpochSeconds: Long): Boolean {
        val timestamp = state.positionUpdatedAtEpochSeconds ?: return false
        val age = nowEpochSeconds - timestamp
        return age in 0..MAX_AGE_SECONDS
    }

       
                                                                                 
                                                                                
                                                                                   
                                                                              
                                                                              
                                                                              
       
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
