package com.example.videodownloader

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/**
 * Shows up as "Video Downloader" in the Share menu of every app. Share a video from any app,
 * pick this, and exactly that video goes into the download queue. No clipboard involved.
 */
class ShareReceiveActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handle(intent)
        finish()
        overridePendingTransition(0, 0)
    }

    private fun handle(i: Intent?) {
        val app = applicationContext
        val url = Grab.extractUrl(i?.getStringExtra(Intent.EXTRA_TEXT))
        if (url.isNullOrBlank()) {
            Toast.makeText(app, "এই Share এ কোনো ভিডিওর লিংক নেই", Toast.LENGTH_LONG).show()
            return
        }
        Grab.queueLink(app, url, false)
    }
}
