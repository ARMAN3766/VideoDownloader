package com.example.videodownloader

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast

/** Puts a link into the download queue (or downloads it as an image). Call on the main thread. */
object Grab {

    fun extractUrl(raw: String?): String? =
        raw?.let { Regex("https?://\\S+").find(it)?.value }?.trim()

    fun queueLink(app: Context, url: String, checkStale: Boolean) {
        val p = app.getSharedPreferences("vd", Context.MODE_PRIVATE)

        // clipboard still holds the video that was taken last time: do not silently download it again
        if (checkStale && url == p.getString("last_grab_url", "")) {
            Toast.makeText(
                app,
                "এটা আগের ভিডিওর লিংক। এখন যেটা দেখছো তার Share → Video Downloader বেছে নাও",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        if (isImageUrl(url)) {
            p.edit().putString("last_grab_url", url).apply()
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
        p.edit().putString("last_grab_url", url).apply()
        Toast.makeText(app, "ডাউনলোড কিউতে যোগ হয়েছে: " + url.takeLast(40), Toast.LENGTH_LONG).show()
    }
}
