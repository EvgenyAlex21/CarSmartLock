package com.carsmartlock.ui

fun shouldHighlightStartEngine(engineRunning: Boolean?): Boolean = engineRunning == false
fun shouldHighlightStopEngine(engineRunning: Boolean?): Boolean = engineRunning == true
fun shouldHighlightArmSecurity(armed: Boolean?): Boolean = armed == false
fun shouldHighlightDisarmSecurity(armed: Boolean?): Boolean = armed == true
