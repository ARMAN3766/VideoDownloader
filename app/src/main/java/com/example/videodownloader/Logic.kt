package com.example.videodownloader

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

// ---------- Data & global state ----------

data class HItem(
    val title: String,
    val url: String,
    val time: Long,
    val uri: String,
    val path: String,
    val priv: Boolean,
    val audio: Boolean,
    val thumb: String? = null,
    val size: Long = 0L,
    val quality: Int = 720
)

object Dl {
    var url by mutableStateOf("")
    var title by mutableStateOf("")
    var thumb by mutableStateOf<String?>(null)
    var quality by mutableStateOf(720)
    var audio by mutableStateOf(false)
    var infoBusy by mutableStateOf(false)
    var status by mutableStateOf("")
    var history by mutableStateOf(listOf<HItem>())
}

val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

// ---------- Small helpers ----------

fun qLabel(q: Int, audio: Boolean): String =
    if (audio) "MP3" else if (q == 0) "Original" else "${q}p"

fun fmtBytes(b: Long): String {
    if (b <= 0) return ""
    val mb = b / 1048576.0
    return if (mb >= 1024) "%.2f GB".format(mb / 1024) else "%.1f MB".format(mb)
}

// ---------- Storage helpers ----------

fun loadHistory(p: SharedPreferences): List<HItem> {
    return try {
        val arr = JSONArray(p.getString("history", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            HItem(
                o.optString("title"), o.optString("url"), o.optLong("time"),
                o.optString("uri"), o.optString("path"),
                o.optBoolean("priv"), o.optBoolean("audio"),
                o.optString("thumb").ifBlank { null },
                o.optLong("size", 0L),
                o.optInt("quality", 720)
            )
        }
    } catch (e: Exception) {
        emptyList()
    }
}

fun saveHistory(p: SharedPreferences, list: List<HItem>) {
    val arr = JSONArray()
    list.forEach { h ->
        val o = JSONObject()
        o.put("title", h.title)
        o.put("url", h.url)
        o.put("time", h.time)
        o.put("uri", h.uri)
        o.put("path", h.path)
        o.put("priv", h.priv)
        o.put("audio", h.audio)
        o.put("thumb", h.thumb ?: "")
        o.put("size", h.size)
        o.put("quality", h.quality)
        arr.put(o)
    }
    p.edit().putString("history", arr.toString()).apply()
}

fun applySecure(a: Activity, on: Boolean) {
    if (on) a.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    else a.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
}

// ---------- Image download ----------

fun isImageUrl(url: String): Boolean {
    val u = url.substringBefore("?").lowercase()
    return listOf(".jpg", ".jpeg", ".png", ".webp", ".gif", ".bmp").any { u.endsWith(it) }
}

fun downloadImage(ctx: Context, rawUrl: String): String {
    val url = rawUrl.trim()
    if (url.isEmpty()) return "লিংক খালি — আগে পেস্ট করো"
    if (!url.startsWith("http")) return "সঠিক লিংক দাও"
    if (!isImageUrl(url)) return "এটা ছবির লিংক নয় (.jpg/.png/.webp/.gif)"

    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = 15000
    conn.readTimeout = 30000
    conn.instanceFollowRedirects = true
    conn.connect()

    val mime = conn.contentType ?: ""
    if (!mime.startsWith("image") && mime.isNotEmpty() && !mime.contains("octet-stream"))
        return "সার্ভার ছবি না, অন্য ফাইল দিচ্ছে ($mime)"

    val ext = when {
        mime.contains("png") -> "png"
        mime.contains("gif") -> "gif"
        mime.contains("webp") -> "webp"
        mime.contains("jpeg") || mime.contains("jpg") -> "jpg"
        else -> url.substringBefore("?").substringAfterLast('.', "jpg").lowercase()
            .let { if (it.length in 3..4) it else "jpg" }
    }
    val bytes = conn.inputStream.use { it.readBytes() }
    conn.disconnect()
    if (bytes.isEmpty()) return "ফাইল খালি এসেছে"

    val name = "IMG_${System.currentTimeMillis()}.$ext"
    return if (Build.VERSION.SDK_INT >= 29) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/$ext")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/VideoDownloader")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw Exception("সেভ করা যায়নি")
        ctx.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
        "ছবি ডাউনলোড হয়েছে: Pictures/VideoDownloader/$name"
    } else {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "VideoDownloader")
        dir.mkdirs()
        File(dir, name).writeBytes(bytes)
        "ছবি ডাউনলোড হয়েছে: ${dir.path}/$name"
    }
}

// ---------- Export finished video to Downloads ----------

fun exportToDownloads(ctx: Context, f: File, folder: String): Pair<String, String> {
    val mime = when (f.extension.lowercase()) {
        "mp4" -> "video/mp4"
        "mp3" -> "audio/mpeg"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        "m4a" -> "audio/mp4"
        else -> "application/octet-stream"
    }
    if (Build.VERSION.SDK_INT >= 29) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, f.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + folder)
        }
        val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw Exception("ফাইল সেভ করা যায়নি")
        ctx.contentResolver.openOutputStream(uri)!!.use { out ->
            f.inputStream().use { it.copyTo(out) }
        }
        return Pair("Downloads/$folder/${f.name}", uri.toString())
    } else {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), folder)
        dir.mkdirs()
        val dest = File(dir, f.name)
        f.copyTo(dest, true)
        return Pair(dest.path, Uri.fromFile(dest).toString())
    }
}

// ---------- Preview info (does not block downloads) ----------

fun fetchInfo() {
    val url = Dl.url
    Dl.infoBusy = true
    Dl.status = "তথ্য আনা হচ্ছে..."
    appScope.launch {
        try {
            val r = withContext(Dispatchers.IO) {
                val req = YoutubeDLRequest(url)
                req.addOption("--no-playlist")
                YoutubeDL.getInstance().getInfo(req)
            }
            Dl.title = r.title ?: ""
            Dl.thumb = r.thumbnail
            Dl.status = ""
        } catch (e: Exception) {
            Dl.status = "Preview পাওয়া যায়নি। তবুও Download চেপে দেখুন।\n" + (e.message ?: "").take(200)
        }
        Dl.infoBusy = false
    }
}

fun deleteItemFile(ctx: Context, h: HItem) {
    try {
        if (h.priv) {
            Uri.parse(h.uri).path?.let { File(it).delete() }
        } else {
            ctx.contentResolver.delete(Uri.parse(h.uri), null, null)
        }
    } catch (e: Exception) {
    }
}
