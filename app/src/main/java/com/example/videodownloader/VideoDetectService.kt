package com.example.videodownloader

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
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
import android.view.accessibility.AccessibilityNodeInfo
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

    // words on the app's own Share button, on our own entry in its share sheet, and on "Copy link"
    private val shareWords = listOf("share", "শেয়ার", "শেইর")
    private val mineWords = listOf("video downloader")
    private val copyWords = listOf("copy link", "copy", "লিংক কপি", "কপি লিংক", "কপি")

    override fun onServiceConnected() {
        super.onServiceConnected()
        Toast.makeText(this, "Floating download button চালু হয়েছে", Toast.LENGTH_SHORT).show()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                val prefs = getSharedPreferences("vd", Context.MODE_PRIVATE)
                // the Floating Download Button switch in Settings
                if (!prefs.getBoolean("bubble_enabled", true)) { hideBubble(); return }
                if (!Settings.canDrawOverlays(this)) { hideBubble(); return }
                val root = rootInActiveWindow ?: return
                val pkg = root.packageName?.toString() ?: return
                if (pkg == packageName) { hideBubble(); return }
                if (pkg == "com.android.systemui") return
                val all = prefs.getBoolean("bubble_all", false)
                val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val playing = pkg in knownApps && audio.isMusicActive
                if (all || playing || findVideoNode(root)) showBubble() else hideBubble()
            }
        }
    }

    private fun findVideoNode(node: AccessibilityNodeInfo): Boolean {
        val cls = node.className?.toString()?.lowercase() ?: ""
        if (videoKeywords.any { cls.contains(it) }) return true
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (findVideoNode(child)) return true
        }
        return false
    }

    /** Finds a short-labelled clickable control (or the clickable parent of the label). */
    private fun findClickable(node: AccessibilityNodeInfo, words: List<String>, maxLen: Int): AccessibilityNodeInfo? {
        val label = (
            (node.contentDescription?.toString() ?: "") + " " +
                (node.text?.toString() ?: "") + " " +
                (node.viewIdResourceName ?: "")
            ).lowercase().trim()
        if (label.isNotEmpty() && label.length <= maxLen && words.any { label.contains(it) }) {
            var n: AccessibilityNodeInfo? = node
            var hops = 0
            while (n != null && hops < 6) {
                if (n.isClickable) return n
                n = n.parent
                hops++
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findClickable(child, words, maxLen)
            if (found != null) return found
        }
        return null
    }

    /** Lists what is on the screen so a missing button can be diagnosed (Settings > Other Settings > copy screen info). */
    private fun dumpScreen(root: AccessibilityNodeInfo?) {
        val sb = StringBuilder()
        fun walk(n: AccessibilityNodeInfo, d: Int) {
            if (sb.length > 7000 || d > 30) return
            val desc = n.contentDescription?.toString() ?: ""
            val txt = n.text?.toString() ?: ""
            if (n.isClickable || desc.isNotEmpty() || txt.isNotEmpty()) {
                val r = Rect()
                n.getBoundsInScreen(r)
                sb.append(n.className).append(" | id=").append(n.viewIdResourceName ?: "")
                    .append(" | desc=").append(desc.take(40))
                    .append(" | text=").append(txt.take(40))
                    .append(" | click=").append(n.isClickable)
                    .append(" | ").append(r.flattenToString()).append('\n')
            }
            for (i in 0 until n.childCount) {
                val c = n.getChild(i) ?: continue
                walk(c, d + 1)
            }
        }
        if (root != null) walk(root, 0)
        val pkg = root?.packageName?.toString() ?: "?"
        getSharedPreferences("vd", Context.MODE_PRIVATE).edit()
            .putString("last_dump", "app=" + pkg + "\n" + sb.toString())
            .apply()
    }

    private fun say(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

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
                            autoCopyLink()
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

    /**
     * Takes the link of the video that is on screen: presses the app's own Share button, then picks
     * Video Downloader in the share sheet (or its "Copy link" option). Each step shows a short message
     * so it is visible where it stops. If nothing can be found it falls back to the copied link.
     */
    private fun autoCopyLink() {
        val root = rootInActiveWindow
        val share = if (root != null) findClickable(root, shareWords, 60) else null
        if (share == null) {
            dumpScreen(root)
            say("Share বাটন পাওয়া যায়নি — ভিডিওর Share চেপে Video Downloader বেছে নাও")
            return
        }
        say("Share চাপা হয়েছে...")
        share.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        var tries = 0
        val poll = object : Runnable {
            override fun run() {
                tries++
                val r = rootInActiveWindow
                val mine = if (r != null) findClickable(r, mineWords, 40) else null
                if (mine != null) {
                    say("Video Downloader পাওয়া গেছে")
                    mine.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    return
                }
                val copy = if (r != null) findClickable(r, copyWords, 30) else null
                if (copy != null) {
                    say("Copy link পাওয়া গেছে")
                    copy.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    handler.postDelayed({ openGrabber() }, 500)
                } else if (tries < 10) {
                    handler.postDelayed(this, 350)
                } else {
                    dumpScreen(r)
                    say("Share শিটে Video Downloader বা Copy link পাওয়া যায়নি — নিজে Video Downloader বেছে নাও")
                }
            }
        }
        handler.postDelayed(poll, 500)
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
