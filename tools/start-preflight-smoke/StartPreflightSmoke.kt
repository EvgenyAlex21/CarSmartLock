package com.carsmartlock.data.source.starline
fun main() {
    check(StarLineCommandSafety.startBlockReason(StarLineState()) == null)
    check(StarLineCommandSafety.startBlockReason(StarLineState(isMoving = true)) != null)
    check(StarLineCommandSafety.startBlockReason(StarLineState(anyDoorOpen = true)) != null)
    check(StarLineCommandSafety.startBlockReason(StarLineState(hoodOpen = true)) != null)
    check(StarLineCommandSafety.startBlockReason(StarLineState(trunkOpen = true)) != null)
    check(StarLineCommandSafety.startBlockReason(StarLineState(engineRunning = true)) != null)
    check(StarLineCommandSafety.startBlockReason(StarLineState(remoteStartActive = true)) != null)
    check(StarLineCommandSafety.startBlockReason(StarLineState(isOnline = false)) != null)
    check(StarLineCommandSafety.startBlockReason(StarLineState(isOnline = true, isMoving = false, anyDoorOpen = false, hoodOpen = false, trunkOpen = false, engineRunning = false, remoteStartActive = false)) == null)
    println("STARLINE_START_PREFLIGHT_UNKNOWN_FIELDS_ALLOWED_EXPLICIT_UNSAFE_BLOCKED_OK")
}
