package com.carsmartlock.domain

import com.carsmartlock.data.model.SourcedValue
import java.time.Duration
import java.time.Instant

/**
 * Selects the freshest real observation. It never substitutes a demo/default
 * value for missing telemetry. A caller may mark the selected value stale
 * using the provided freshness window.
 */
class VehicleAggregator(
    private val freshnessWindow: Duration = Duration.ofMinutes(5)
) {
    fun <T> newest(
        first: SourcedValue<T>?,
        second: SourcedValue<T>?,
        now: Instant = Instant.now()
    ): SourcedValue<T>? {
        val selected = listOfNotNull(first, second).maxByOrNull { it.observedAt } ?: return null
        val stale = selected.observedAt.isBefore(now.minus(freshnessWindow))
        return selected.copy(isStale = stale)
    }
}
