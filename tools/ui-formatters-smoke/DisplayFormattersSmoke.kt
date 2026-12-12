package com.carsmartlock.ui

import java.util.Locale

fun main() {
    val previous = Locale.getDefault()
    try {
        Locale.setDefault(Locale.US)
        check(formatSimBalance(1541.0, "RUB") == "1,541.00 ₽")
        check(formatSimBalance(null, "RUB") == null)
        check(formatSimBalance(Double.NaN, "RUB") == null)
        check(formatEpochTimestamp(0L) == null)
        check(formatEpochTimestamp(1L) == null)
        check(formatEpochTimestamp(null) == null)
        val placeholderTimestamp: Long? = 1L
        check(placeholderTimestamp?.let(::formatEpochTimestamp) == null)
        check(!formatEpochTimestamp(1_796_851_609L).isNullOrBlank())

        Locale.setDefault(Locale.GERMANY)
        check(formatSimBalance(1541.0, "RUB") == "1.541,00 ₽")
        println("CARSMARTLOCK_UI_FORMATTERS_SMOKE_OK")
    } finally {
        Locale.setDefault(previous)
    }
}
