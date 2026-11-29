package com.example.videodownloader

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast

/**
 * Invisible screen opened by the floating button. Android only lets an app read the clipboard
 * while one of its windows has focus, so this briefly takes focus, reads the copied link,
 * puts it in the download queue and closes again.
 */
class ClipGrabActivity : Activity() {
    private var done = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && !done) {
            done = true
            grab()
            finish()
            overridePendingTransition(0, 0)
        }
    }

    private fun grab() {
        val app = applicationContext
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip
        val raw = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).coerceToText(this)?.toString() else null
        // copied text may contain words around the link, take the link itself
        val url = raw?.let { Regex("https?://\\S+").find(it)?.value }?.trim()

        if (url.isNullOrBlank()) {
            Toast.makeText(app, "আগে ভিডিওর Share → Copy link করো, তারপর এই বাটনে চাপো", Toast.LENGTH_LONG).show()
            return
        }
        val p = app.getSharedPreferences("vd", Context.MODE_PRIVATE)

        if (isImageUrl(url)) {
            Toast.makeText(app, "ছবি ডাউনলোড হচ্ছে...", Toast.LENGTH_SHORT).show()
            val handler = Handler(Looper.getMainLooper())
            Thread {
                val m = try { downloadImage(app, url) } catch (e: Exception) { "ছবি ডাউনলোড ব্যর্থ" }
                handler.post { Toast.makeText(app, m, Toast.LENGTH_LONG).show() }
            }.start()
            return
        }

        DownloadManager.init(app)
        // only block a link that is being downloaded right now; finished, failed or cancelled ones download again
        val running = DownloadManager.tasks.any {
            it.url == url && (it.status == DlStatus.WAITING || it.status == DlStatus.DOWNLOADING || it.status == DlStatus.PAUSED)
        }
        if (running) {
            Toast.makeText(app, "এই ভিডিও ইতিমধ্যে ডাউনলোড হচ্ছে বা কিউতে আছে (Downloads এ দেখো)", Toast.LENGTH_LONG).show()
            return
        }
        DownloadManager.tasks.filter { it.url == url }.forEach { DownloadManager.remove(it.id) }

        val folder = (p.getString("folder", "VideoDownloader") ?: "VideoDownloader").ifBlank { "VideoDownloader" }
        DownloadManager.enqueue(
            url, p.getInt("default_quality", 720), p.getBoolean("default_audio", false),
            p.getBoolean("priv_default", false), "", null, folder
        )
        Toast.makeText(app, "ডাউনলোড কিউতে যোগ হয়েছে", Toast.LENGTH_SHORT).show()
    }
}
