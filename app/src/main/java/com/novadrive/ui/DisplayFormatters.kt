package com.novadrive.ui

import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val MIN_VALID_EPOCH_SECONDS = 946_684_800L // 2000-01-01; filters API sentinel values such as 0/1.

/** Returns null for absent/placeholder timestamps instead of rendering 1970. */
internal fun formatEpochTimestamp(epochSeconds: Long?): String? {
    val timestamp = epochSeconds?.takeIf { it >= MIN_VALID_EPOCH_SECONDS } ?: return null
    return runCatching {
        DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss", Locale.getDefault())
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochSecond(timestamp))
    }.getOrNull() ?: "Время неизвестно"
}

/** Formats SIM balance using the device locale and a readable currency suffix. */
internal fun formatSimBalance(value: Double?, currency: String?): String? {
    if (value == null || !value.isFinite()) return null
    val amount = NumberFormat.getNumberInstance(Locale.getDefault()).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }.format(value)

    val rawCurrency = currency?.trim()?.takeIf { it.isNotEmpty() }
    val suffix = when (rawCurrency?.uppercase(Locale.ROOT)) {
        "RUB", "RUR" -> "₽"
        "USD" -> "$"
        "EUR" -> "€"
        "GBP" -> "£"
        "CNY" -> "¥"
        else -> rawCurrency
    }
    return if (suffix == null) amount else "$amount $suffix"
}
