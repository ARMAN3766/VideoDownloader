package com.example.videodownloader

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** State of the link currently typed/pasted on the Home screen. */
object Pv {
    var url by mutableStateOf("")
    var title by mutableStateOf("")
    var thumb by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    var ready by mutableStateOf(false)
    var isImage by mutableStateOf(false)
    var error by mutableStateOf("")
    var msg by mutableStateOf("")
    var audio by mutableStateOf(false)
    var quality by mutableStateOf(720)   // 0 = best / original
    var priv by mutableStateOf(false)

    fun applyDefaults(p: SharedPreferences) {
        quality = p.getInt("default_quality", 720)
        audio = p.getBoolean("default_audio", false)
        priv = p.getBoolean("priv_default", false)
    }

    fun clearResult() {
        title = ""
        thumb = null
        busy = false
        ready = false
        isImage = false
        error = ""
    }

    fun clearAll(p: SharedPreferences) {
        url = ""
        clearResult()
        applyDefaults(p)
    }

    /** Looks the link up (title + thumbnail). Cancelled automatically when the link changes. */
    suspend fun search(u: String) {
        if (isImageUrl(u)) {
            isImage = true
            thumb = u
            title = "Image"
            ready = true
            return
        }
        busy = true
        try {
            val r = withContext(Dispatchers.IO) {
                val req = YoutubeDLRequest(u)
                req.addOption("--no-playlist")
                YoutubeDL.getInstance().getInfo(req)
            }
            if (url.trim() != u) return
            title = r.title ?: ""
            thumb = r.thumbnail
            ready = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (url.trim() == u) {
                error = "Preview পাওয়া যায়নি — তবুও Download চাপলে Settings-এর কোয়ালিটিতে ডাউনলোড হবে"
            }
        } finally {
            busy = false
        }
    }
}
