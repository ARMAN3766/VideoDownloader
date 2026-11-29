package com.example.videodownloader

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.ImageButton
import android.widget.Toast
import kotlin.math.abs

class VideoDetectService : AccessibilityService() {

    private var wm: WindowManager? = null
    private var bubble: ImageButton? = null
    private val handler = Handler(Looper.getMainLooper())

    // class names that clearly mean a video player is on screen
    private val videoKeywords = listOf("videoview", "playerview", "exoplayer")

    // apps where videos are watched: the button shows there while a video is playing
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
                val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val playing = pkg in knownApps && audio.isMusicActive
                if (all || playing || findVideoNode(root)) showBubble() else hideBubble()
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
        val p = getSharedPreferences("vd", Context.MODE_PRIVATE)
        val dm = resources.displayMetrics
        val size = 150

        val btn = ImageButton(this).apply {
            setImageResource(android.R.drawable.stat_sys_download_done)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#7C4DFF"))
            }
        }
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val lp = WindowManager.LayoutParams(
            size, size, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = p.getInt("bubble_x", dm.widthPixels - size - 24).coerceIn(0, dm.widthPixels - size)
            y = p.getInt("bubble_y", dm.heightPixels / 2).coerceIn(0, dm.heightPixels - size)
        }

        // short tap = download; press and hold, then drag = move the button
        btn.setOnTouchListener(object : View.OnTouchListener {
            var startX = 0f
            var startY = 0f
            var origX = 0
            var origY = 0
            var dragging = false
            var moved = false
            var pending: Runnable? = null

            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = e.rawX
                        startY = e.rawY
                        origX = lp.x
                        origY = lp.y
                        dragging = false
                        moved = false
                        val r = Runnable {
                            dragging = true
                            v.alpha = 0.6f
                            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        }
                        pending = r
                        handler.postDelayed(r, 350)
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - startX).toInt()
                        val dy = (e.rawY - startY).toInt()
                        if (!dragging && (abs(dx) > 20 || abs(dy) > 20)) {
                            pending?.let { handler.removeCallbacks(it) }
                            moved = true
                        }
                        if (dragging) {
                            lp.x = (origX + dx).coerceIn(0, dm.widthPixels - size)
                            lp.y = (origY + dy).coerceIn(0, dm.heightPixels - size)
                            runCatching { wm.updateViewLayout(v, lp) }
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        pending?.let { handler.removeCallbacks(it) }
                        v.alpha = 1f
                        if (dragging) {
                            p.edit().putInt("bubble_x", lp.x).putInt("bubble_y", lp.y).apply()
                        } else if (!moved && e.actionMasked == MotionEvent.ACTION_UP) {
                            openGrabber()
                        }
                        dragging = false
                    }
                }
                return true
            }
        })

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
