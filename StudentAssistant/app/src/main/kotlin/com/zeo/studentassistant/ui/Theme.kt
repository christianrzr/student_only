package com.zeo.studentassistant.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF2F5D50),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5E8E0),
    onPrimaryContainer = Color(0xFF0C2A21),
    secondaryContainer = Color(0xFFE6EBE8),
    onSecondaryContainer = Color(0xFF1C2421),
    background = Color(0xFFFAFAF8),
    surface = Color(0xFFFAFAF8),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9DD1BF),
    onPrimary = Color(0xFF05372A),
    primaryContainer = Color(0xFF1F4A3D),
    onPrimaryContainer = Color(0xFFD5E8E0),
    secondaryContainer = Color(0xFF2B3230),
    onSecondaryContainer = Color(0xFFDDE4E0),
    background = Color(0xFF111413),
    surface = Color(0xFF111413),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
