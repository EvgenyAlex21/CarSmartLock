package com.carsmartlock.data.history

import com.carsmartlock.data.source.starline.StarLineAlarmFlags
import com.carsmartlock.data.source.starline.StarLineState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StarLineHistoryDiffTest {
    @Test
    fun recordsOnlyObservedTransitions() {
        val before = StarLineState(
            isArmed = false,
            engineRunning = false,
            anyDoorOpen = false,
            alarmTriggered = false
        )
        val after = StarLineState(
            isArmed = true,
            engineRunning = true,
            anyDoorOpen = true,
            alarmTriggered = false,
            updatedAtEpochSeconds = 1_800_000_000L
        )

        val events = StarLineHistoryDiff.between(before, after, 1_800_000_001L)

        assertEquals(3, events.size)
        assertTrue(events.any { it.title == "Охрана" && it.detail == "Охрана включена" })
        assertTrue(events.any { it.title == "Двигатель" && it.detail == "Двигатель работает" })
        assertTrue(events.any { it.title == "Двери" && it.detail == "Открыта одна или несколько дверей" })
        assertTrue(events.all { it.occurredAtEpochSeconds == 1_800_000_000L })
    }

    @Test
    fun firstSnapshotDoesNotCreateFalseEvents() {
        val events = StarLineHistoryDiff.between(null, StarLineState(isArmed = true), 1_800_000_000L)
        assertTrue(events.isEmpty())
    }

    @Test
    fun cachedSnapshotDoesNotCreateDuplicateEvents() {
        val before = StarLineState(isArmed = false)
        val cached = StarLineState(isArmed = true, isCachedResponse = true)
        assertTrue(StarLineHistoryDiff.between(before, cached).isEmpty())
    }

    @Test
    fun logsSensorFlagOnlyWhenItAppears() {
        val before = StarLineState(alarmFlags = StarLineAlarmFlags(shockHigh = false, tilt = false))
        val after = StarLineState(alarmFlags = StarLineAlarmFlags(shockHigh = true, tilt = true))
        val events = StarLineHistoryDiff.between(before, after, 1_800_000_000L)
        assertEquals(2, events.size)
        assertTrue(events.any { it.title == "Датчик удара · высокий уровень" })
        assertTrue(events.any { it.title == "Датчик наклона" })
    }
}
