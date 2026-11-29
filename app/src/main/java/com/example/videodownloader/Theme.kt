package com.example.videodownloader

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

val Purple = Color(0xFF7C4DFF)
val PurpleDark = Color(0xFF5B34E0)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = if (dark) {
        darkColorScheme(
            primary = Color(0xFFB39DFF),
            onPrimary = Color(0xFF1B0B5E),
            primaryContainer = Color(0xFF3B2A8C),
            background = Color(0xFF12101C),
            surface = Color(0xFF1C1930),
            surfaceVariant = Color(0xFF2A2644)
        )
    } else {
        lightColorScheme(
            primary = Purple,
            onPrimary = Color.White,
            primaryContainer = Color(0xFFEDE7FF),
            background = Color(0xFFF6F2FF),
            surface = Color.White,
            surfaceVariant = Color(0xFFEFE9FF)
        )
    }
    MaterialTheme(colorScheme = scheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            content = content
        )
    }
}
