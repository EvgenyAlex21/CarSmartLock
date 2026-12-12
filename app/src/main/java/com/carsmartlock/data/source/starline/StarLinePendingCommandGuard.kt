package com.carsmartlock.data.source.starline

                                                                                  
internal enum class PendingArmDecision {
    NONE,
    RESOLVED,
    UNKNOWN_STATE,
    BLOCK_RETRY,
    EXPIRED
}

internal object StarLinePendingCommandGuard {
    fun evaluate(
        currentArmed: Boolean?,
        pendingTarget: Boolean?,
        pendingAtMillis: Long,
        nowMillis: Long,
        timeoutMillis: Long
    ): PendingArmDecision {
        if (pendingTarget == null) return PendingArmDecision.NONE
                                                                                 
                                                                      
        if (currentArmed == null) return PendingArmDecision.UNKNOWN_STATE
        if (currentArmed == pendingTarget) return PendingArmDecision.RESOLVED

                                                                                      
        val age = nowMillis - pendingAtMillis
        return if (pendingAtMillis <= 0L || age < 0L || age < timeoutMillis) {
            PendingArmDecision.BLOCK_RETRY
        } else {
            PendingArmDecision.EXPIRED
        }
    }
}
