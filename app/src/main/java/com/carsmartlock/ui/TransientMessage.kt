package com.carsmartlock.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay

@Composable
fun AutoClearTransientMessage(
    message: String?,
    timeoutMillis: Long = 5_000L,
    onClear: () -> Unit
) {
    LaunchedEffect(message) {
        if (!message.isNullOrBlank()) {
            delay(timeoutMillis)
            onClear()
        }
    }
}
