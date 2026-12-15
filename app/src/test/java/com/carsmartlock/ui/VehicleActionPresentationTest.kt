package com.carsmartlock.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleActionPresentationTest {
    @Test
    fun engineButtonsFollowConfirmedEngineState() {
        assertTrue(shouldHighlightStartEngine(false))
        assertFalse(shouldHighlightStopEngine(false))
        assertFalse(shouldHighlightStartEngine(true))
        assertTrue(shouldHighlightStopEngine(true))
        assertFalse(shouldHighlightStartEngine(null))
        assertFalse(shouldHighlightStopEngine(null))
    }

    @Test
    fun securityButtonsAndQuietVariantsFollowConfirmedArmedState() {
        assertTrue(shouldHighlightArmSecurity(false))
        assertFalse(shouldHighlightDisarmSecurity(false))
        assertFalse(shouldHighlightArmSecurity(true))
        assertTrue(shouldHighlightDisarmSecurity(true))
        assertFalse(shouldHighlightArmSecurity(null))
        assertFalse(shouldHighlightDisarmSecurity(null))
    }
}
