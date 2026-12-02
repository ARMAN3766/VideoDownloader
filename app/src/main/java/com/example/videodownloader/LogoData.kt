package com.example.videodownloader

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp

/** The app logo: a small copy of the logo image kept inside the code (a drawn logo is used if it cannot be read). */
object LogoData {
    private val parts = listOf(
        "iVBORw0KGgoAAAANSUhEUgAAAGAAAABgCAMAAADVRocKAAAAkFBMVEX+/v/7+cj94CX9yRjj6fTYzLV1zvfqqmOqqK7ugo+hh3FI",
        "neZbe6LnVaSpUam2KNFnWnRrKZ8YWu4lUmQhNrEzND0jH6EfHzfXB6uYCNVrBuRiB5E+B7M8ALY5BnIhA8YiA4shA28cB1MYCzMa",
        "AU0DCcYDAb4GBHQJBkgJAUUGAEUHBx0EARwCACkBABEAAAF6+/eKAAAR7UlEQVR42oVai4KiOhL1tmgziBKEQAt0hISWN/z/3+2p",
        "CGAAAElFTkSuQmCC"
    )
    val bitmap: ImageBitmap? by lazy {
        try {
            val bytes = Base64.decode(parts.joinToString(""), Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } catch (e: Exception) {
            null
        }
    }
}

@Composable
fun AppLogo(size: Dp) {
    val bmp = LogoData.bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = "Video Downloader",
            modifier = Modifier.size(size).clip(RoundedCornerShape(size * 0.22f))
        )
    } else {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(size * 0.22f)).background(Accent.primary),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Default.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.6f)) }
    }
}
