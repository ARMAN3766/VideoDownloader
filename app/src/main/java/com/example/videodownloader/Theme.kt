package com.example.videodownloader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.compose.ui.unit.Dp

object Accent {
    val choices = listOf(
        Color(0xFF7C4DFF), Color(0xFF1E9BFF), Color(0xFFFF4D9D), Color(0xFF22C55E), Color(0xFFFF8A1F)
    )
    var idx by mutableStateOf(0)
    val primary: Color get() = choices[idx.coerceIn(0, choices.size - 1)]
}

object Lang {
    var bn by mutableStateOf(false)
}

/** Text in English or Bengali depending on the language chosen in Settings. */
fun tr(en: String, bn: String): String = if (Lang.bn) bn else en

val Navy = Color(0xFF0B0720)
val NavyLight = Color(0xFF1A0F4A)
val CardBg = Color(0xFF1B1347)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = Accent.primary,
        onPrimary = Color.White,
        primaryContainer = Color(0xFF2A1F66),
        background = Navy,
        onBackground = Color.White,
        surface = CardBg,
        onSurface = Color.White,
        surfaceVariant = Color(0xFF2A1F66),
        onSurfaceVariant = Color(0xFFD7CCFF),
        error = Color(0xFFFF6B6B)
    )
    MaterialTheme(colorScheme = scheme) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Navy, NavyLight)))) {
            Surface(modifier = Modifier.fillMaxSize(), color = Color.Transparent, content = content)
        }
    }
}

/**
 * The app logo. If the logo image is added to the project as res/drawable-nodpi/app_logo.png it is
 * shown here; until then a drawn logo is shown.
 */
@Composable
fun AppLogo(size: Dp) {
    val ctx = LocalContext.current
    val id = ctx.resources.getIdentifier("app_logo", "drawable", ctx.packageName)
    if (id != 0) {
        Image(
            painter = painterResource(id),
            contentDescription = "Video Downloader",
            modifier = Modifier.size(size).clip(RoundedCornerShape(size * 0.22f))
        )
    } else {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(size * 0.22f))
                .background(Brush.verticalGradient(listOf(Accent.primary, Color(0xFF2B1A7A)))),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Default.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.6f)) }
    }
}
