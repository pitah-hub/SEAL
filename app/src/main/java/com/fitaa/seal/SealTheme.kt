package com.fitaa.seal

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// From the Rules & Allocation mockup: deep navy, teal = savings, violet = reinvestment, green = free cash
private val SealColors = darkColorScheme(
    primary = Color(0xFF2DD4BF),
    onPrimary = Color(0xFF00201C),
    secondary = Color(0xFF8B5CF6),
    onSecondary = Color.White,
    tertiary = Color(0xFF34D399),
    background = Color(0xFF0B1026),
    onBackground = Color(0xFFE6E9F5),
    surface = Color(0xFF141A35),
    onSurface = Color(0xFFE6E9F5),
    surfaceVariant = Color(0xFF1B2347),
    onSurfaceVariant = Color(0xFFB9C0DD)
)

@Composable
fun SealTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = SealColors, content = content)
}
