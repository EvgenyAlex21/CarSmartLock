package com.carsmartlock.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val NovaColors = darkColorScheme(
    primary = Color(0xFF72E6C2),
    onPrimary = Color(0xFF09231C),
    primaryContainer = Color(0xFF183D34),
    onPrimaryContainer = Color(0xFFC9F8E8),
    secondary = Color(0xFF84B7FF),
    onSecondary = Color(0xFF08213F),
    tertiary = Color(0xFFFFC56B),
    background = Color(0xFF090E15),
    onBackground = Color(0xFFF2F6F8),
    surface = Color(0xFF121B26),
    onSurface = Color(0xFFF2F6F8),
    surfaceVariant = Color(0xFF1B2937),
    onSurfaceVariant = Color(0xFF9AAAB8),
    outline = Color(0xFF344454),
    error = Color(0xFFFF7777)
)

@Composable
fun CarSmartLockTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NovaColors,
        typography = MaterialTheme.typography,
        content = content
    )
}
