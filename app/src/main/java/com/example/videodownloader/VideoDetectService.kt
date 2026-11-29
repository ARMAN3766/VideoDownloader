package com.example.videodownloader

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.ImageButton
import android.widget.Toast

class VideoDetectService : AccessibilityService() {

    private var wm: WindowManager? = null
    private var bubble: ImageButton? = null

    // class-name hints inside the screen
    private val videoKeywords = listOf(
        "videoview", "playerview", "exoplayer", "surfaceview",
        "textureview", "player", "video", "youtube", "webview"
    )

    // apps where videos are normally watched: the button is shown there without guessing
    private val knownApps = setOf(
        "com.google.android.youtube", "com.instagram.android", "com.facebook.katana",
        "com.facebook.lite", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
        "com.twitter.android", "com.pinterest", "com.snapchat.android",
        "com.reddit.frontpage", "org.telegram.messenger", "com.whatsapp",
        "com.vimeo.android.videoapp", "com.dailymotion.dailymotion",
        "com.android.chrome", "org.mozilla.firefox", "com.brave.browser",
        "com.microsoft.emmx", "com.opera.browser", "com.sec.android.app.sbrowser",
        "com.UCMobile.intl"
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        Toast.makeText(this, "Floating download button চালু হয়েছে", Toast.LENGTH_SHORT).show()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                if (!Settings.canDrawOverlays(this)) { hideBubble(); return }
                val root = rootInActiveWindow ?: return
                val pkg = root.packageName?.toString() ?: return
                if (pkg == packageName) { hideBubble(); return }
                if (pkg == "com.android.systemui") return
                val all = getSharedPreferences("vd", Context.MODE_PRIVATE).getBoolean("bubble_all", false)
                if (all || pkg in knownApps || findVideoNode(root)) showBubble() else hideBubble()
            }
        }
    }

    private fun findVideoNode(node: android.view.accessibility.AccessibilityNodeInfo): Boolean {
        val cls = node.className?.toString()?.lowercase() ?: ""
        if (videoKeywords.any { cls.contains(it) }) return true
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (findVideoNode(child)) return true
        }
        return false
    }

    private fun showBubble() {
        if (bubble != null) return
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        this.wm = wm
        val btn = ImageButton(this).apply {
            setImageResource(android.R.drawable.stat_sys_download_done)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#7C4DFF"))
            }
            setOnClickListener { openGrabber() }
        }
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val lp = WindowManager.LayoutParams(
            150, 150, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            x = 24
        }
        runCatching { wm.addView(btn, lp) }
        bubble = btn
    }

    private fun hideBubble() {
        bubble?.let { runCatching { wm?.removeViewImmediate(it) } }
        bubble = null
    }

    /** The clipboard can only be read by a focused window, so hand over to the invisible grabber screen. */
    private fun openGrabber() {
        try {
            startActivity(
                Intent(this, ClipGrabActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            )
        } catch (e: Exception) {
            Toast.makeText(this, "বাটন কাজ করেনি: " + (e.message ?: "").take(80), Toast.LENGTH_LONG).show()
        }
    }

    override fun onInterrupt() { hideBubble() }

    override fun onDestroy() {
        super.onDestroy()
        hideBubble()
    }
}
