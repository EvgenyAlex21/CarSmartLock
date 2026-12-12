package com.novadrive.data.source.starline

fun main() {
    check(StarLinePendingCommandGuard.evaluate(false, null, 0L, 10_000L, 120_000L) == PendingArmDecision.NONE)
    check(StarLinePendingCommandGuard.evaluate(true, true, 1_000L, 2_000L, 120_000L) == PendingArmDecision.RESOLVED)
    check(StarLinePendingCommandGuard.evaluate(false, true, 1_000L, 2_000L, 120_000L) == PendingArmDecision.BLOCK_RETRY)
    check(StarLinePendingCommandGuard.evaluate(false, true, 10_000L, 9_000L, 120_000L) == PendingArmDecision.BLOCK_RETRY)
    check(StarLinePendingCommandGuard.evaluate(false, true, 1_000L, 121_000L, 120_000L) == PendingArmDecision.EXPIRED)
    println("STARLINE_PENDING_COMMAND_GUARD_OK")
}
