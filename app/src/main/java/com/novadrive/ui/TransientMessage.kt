package com.novadrive.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay

/** Clears short-lived operation and validation feedback after it has been readable. */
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
