package com.example.videodownloader

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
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
        val url = Grab.extractUrl(raw)
        if (url.isNullOrBlank()) {
            Toast.makeText(app, "লিংক পাওয়া যায়নি। ভিডিওর Share → Video Downloader বেছে নাও", Toast.LENGTH_LONG).show()
            return
        }
        Grab.queueLink(app, url, true)
    }
}
