package com.carsmartlock.domain

import com.carsmartlock.data.model.SourcedValue
import com.carsmartlock.data.model.VehicleSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class VehicleAggregatorTest {
    @Test
    fun selectsNewestObservationAcrossProviders() {
        val now = Instant.parse("2026-12-09T12:00:00Z")
        val tenet = SourcedValue(45.0, VehicleSource.TENET, now.minusSeconds(60))
        val starLine = SourcedValue(47.0, VehicleSource.STARLINE, now.minusSeconds(10))
        val selected = VehicleAggregator(Duration.ofMinutes(5)).newest(tenet, starLine, now)
        assertNotNull(selected)
        assertEquals(47.0, selected!!.value, 0.001)
        assertEquals(VehicleSource.STARLINE, selected.source)
        assertTrue(!selected.isStale)
    }

    @Test
    fun missingValuesRemainMissing() {
        assertEquals(null, VehicleAggregator().newest<Double>(null, null))
    }
}
