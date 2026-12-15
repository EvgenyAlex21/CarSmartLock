package com.carsmartlock.ui

/**
 * A filled green action indicates the command that matches the last confirmed vehicle state:
 * start/arm when the corresponding feature is off, stop/disarm when it is on.
 * Unknown telemetry never selects either command.
 */
fun shouldHighlightStartEngine(engineRunning: Boolean?): Boolean = engineRunning == false
fun shouldHighlightStopEngine(engineRunning: Boolean?): Boolean = engineRunning == true
fun shouldHighlightArmSecurity(armed: Boolean?): Boolean = armed == false
fun shouldHighlightDisarmSecurity(armed: Boolean?): Boolean = armed == true
