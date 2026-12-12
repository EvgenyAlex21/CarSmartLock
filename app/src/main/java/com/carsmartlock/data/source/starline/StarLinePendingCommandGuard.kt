package com.carsmartlock.data.source.starline

/** Pure safety policy for resolving a previously submitted ARM/DISARM request. */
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
        // Never resolve or expire a pending command from an incomplete snapshot.
        // A missing arm state cannot prove either success or failure.
        if (currentArmed == null) return PendingArmDecision.UNKNOWN_STATE
        if (currentArmed == pendingTarget) return PendingArmDecision.RESOLVED

        // A clock rollback must not make an unresolved command immediately retryable.
        val age = nowMillis - pendingAtMillis
        return if (pendingAtMillis <= 0L || age < 0L || age < timeoutMillis) {
            PendingArmDecision.BLOCK_RETRY
        } else {
            PendingArmDecision.EXPIRED
        }
    }
}
