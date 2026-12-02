package com.example.videodownloader

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.compose.runtime.mutableStateListOf
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class DlStatus { WAITING, DOWNLOADING, PAUSED, COMPLETED, FAILED, CANCELLED }

data class DlTask(
    val id: String,
    val url: String,
    val title: String,
    val thumb: String?,
    val quality: Int,
    val audio: Boolean,
    val priv: Boolean,
    val folder: String,
    val createdAt: Long,
    val status: DlStatus = DlStatus.WAITING,
    val progress: Float = 0f,
    val speed: String = "",
    val eta: String = "",
    val size: String = "",
    val retries: Int = 0,
    val error: String = "",
    val userPaused: Boolean = false
)

/**
 * Real download queue. Every request is its own task, saved to storage, so it survives
 * app restarts. Up to MAX_PARALLEL tasks download at once, the rest wait in order.
 * There is no limit on how many tasks can be queued.
 */
object DownloadManager {
    const val MAX_PARALLEL = 2
    const val MAX_RETRY = 5

    val tasks = mutableStateListOf<DlTask>()

    private var appCtx: Context? = null
    private lateinit var prefs: SharedPreferences
    private val jobs = HashMap<String, Job>()
    private val cancelled: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val infoTried: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private var lastSave = 0L
    private var lastNotif = 0L
    private val sizeRe = Regex("""of\s+~?\s*([\d.]+\s?[KMGT]?i?B)""")
    private val speedRe = Regex("""at\s+([\d.]+\s?[KMGT]?i?B/s)""")

    private fun app(): Context = appCtx!!

    fun init(ctx: Context) {
        if (appCtx != null) return
        appCtx = ctx.applicationContext
        prefs = ctx.applicationContext.getSharedPreferences("vd", Context.MODE_PRIVATE)
        Dl.history = loadHistory(prefs)
        load()
        pump()
    }

    /** Everything that is in the Downloading list (queued, running, paused). */
    fun activeCount(): Int = tasks.count {
        it.status == DlStatus.WAITING || it.status == DlStatus.DOWNLOADING || it.status == DlStatus.PAUSED
    }

    /** Tasks that actually need the background service (a download paused by the user does not). */
    fun runningCount(): Int = tasks.count {
        it.status == DlStatus.WAITING || it.status == DlStatus.DOWNLOADING || (it.status == DlStatus.PAUSED && !it.userPaused)
    }

    fun isDuplicate(url: String): Boolean {
        val u = url.trim()
        return tasks.any { it.url == u && it.status != DlStatus.CANCELLED } || Dl.history.any { it.url == u }
    }

    fun enqueue(url: String, quality: Int, audio: Boolean, priv: Boolean, title: String, thumb: String?, folder: String) {
        val t = DlTask(
            id = UUID.randomUUID().toString().replace("-", "").take(12),
            url = url.trim(), title = title, thumb = thumb, quality = quality,
            audio = audio, priv = priv, folder = folder, createdAt = System.currentTimeMillis()
        )
        tasks.add(t)
        persist()
        pump()
    }

    /** Stops one download but keeps what was already downloaded, so Resume continues from there. */
    fun pause(id: String) {
        val t = tasks.firstOrNull { it.id == id } ?: return
        if (t.userPaused || (t.status != DlStatus.DOWNLOADING && t.status != DlStatus.WAITING && t.status != DlStatus.PAUSED)) return
        cancelled.add(id)
        jobs[id]?.cancel()
        setT(id) { it.copy(status = DlStatus.PAUSED, userPaused = true, speed = "", eta = "", error = "") }
        persist()
        Thread {
            try { YoutubeDL.getInstance().destroyProcessById(id) } catch (_: Throwable) {}
        }.start()
        pump()
    }

    fun resume(id: String) {
        val t = tasks.firstOrNull { it.id == id } ?: return
        if (!t.userPaused) return
        cancelled.remove(id)
        setT(id) { it.copy(status = DlStatus.WAITING, userPaused = false, error = "") }
        persist()
        pump()
    }

    fun cancel(id: String) {
        if (tasks.none { it.id == id }) return
        cancelled.add(id)
        jobs[id]?.cancel()
        setT(id) { it.copy(status = DlStatus.CANCELLED, userPaused = false, speed = "", eta = "", progress = 0f, error = "") }
        persist()
        Thread {
            try { YoutubeDL.getInstance().destroyProcessById(id) } catch (_: Throwable) {}
            cleanWork(id)
        }.start()
        pump()
    }

    fun retry(id: String) {
        val t = tasks.firstOrNull { it.id == id } ?: return
        if (t.status != DlStatus.FAILED && t.status != DlStatus.CANCELLED) return
        cancelled.remove(id)
        setT(id) { it.copy(status = DlStatus.WAITING, error = "", retries = 0, speed = "", eta = "") }
        persist()
        pump()
    }

    fun remove(id: String) {
        val t = tasks.firstOrNull { it.id == id } ?: return
        if (t.status == DlStatus.DOWNLOADING || t.status == DlStatus.WAITING || t.status == DlStatus.PAUSED) return
        tasks.removeAll { it.id == id }
        persist()
        Thread { cleanWork(id) }.start()
    }

    // ---------- scheduling ----------

    fun pump() {
        if (appCtx == null) return
        for (t in tasks.toList()) {
            val running = tasks.count { it.status == DlStatus.DOWNLOADING }
            if (running >= MAX_PARALLEL) break
            if (t.status == DlStatus.WAITING && !jobs.containsKey(t.id) && !cancelled.contains(t.id)) startJob(t.id)
        }
        DownloadService.sync(app())
    }

    private fun startJob(id: String) {
        setT(id) { it.copy(status = DlStatus.DOWNLOADING, error = "") }
        jobs[id] = appScope.launch {
            try {
                runTask(id)
            } finally {
                jobs.remove(id)
                pump()
            }
        }
    }

    private suspend fun runTask(id: String) {
        var attempt = 0
        while (true) {
            val t = tasks.firstOrNull { it.id == id } ?: return
            if (cancelled.contains(id) || t.status == DlStatus.CANCELLED) return
            setT(id) { it.copy(status = DlStatus.DOWNLOADING, error = "") }
            try {
                val item = withContext(Dispatchers.IO) { downloadOnce(t) }
                complete(id, item)
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (cancelled.contains(id)) return
                attempt++
                val raw = (e.message ?: "unknown")
                val msg = friendly(raw).take(300)
                if (isFatal(raw) || attempt > MAX_RETRY) {
                    setT(id) { it.copy(status = DlStatus.FAILED, error = msg, retries = attempt, speed = "", eta = "") }
                    persist()
                    DownloadService.notifyDone(app(), t.title.ifBlank { t.url }, false)
                    return
                }
                setT(id) {
                    it.copy(
                        status = DlStatus.PAUSED, retries = attempt, speed = "", eta = "",
                        error = "আবার চেষ্টা হবে ($attempt/$MAX_RETRY): $msg"
                    )
                }
                persist()
                delay(minOf(60_000L, 5_000L * (1L shl (attempt - 1))))
                while (!online()) delay(3_000L)
            }
        }
    }

    private fun downloadOnce(t: DlTask): HItem {
        val ctx = app()
        val base = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        val work = File(base, "work_" + t.id)   // kept between retries so yt-dlp can resume .part files
        work.mkdirs()

        if (t.thumb == null && infoTried.add(t.id)) {
            try {
                val r = YoutubeDL.getInstance().getInfo(YoutubeDLRequest(t.url).apply { addOption("--no-playlist") })
                val ti = r.title ?: ""
                val th = r.thumbnail
                appScope.launch {
                    setT(t.id) { x -> x.copy(title = if (x.title.isBlank()) ti else x.title, thumb = th ?: x.thumb) }
                    persist()
                }
            } catch (_: Exception) {
            }
        }

        val req = YoutubeDLRequest(t.url)
        req.addOption("--no-playlist")
        req.addOption("--retries", "3")
        req.addOption("--fragment-retries", "10")
        req.addOption("-o", work.absolutePath + "/%(title).100s.%(ext)s")
        if (t.audio) {
            req.addOption("-x")
            req.addOption("--audio-format", "mp3")
        } else {
            val q = t.quality
            val sel = if (q == 0) "bv*+ba/b" else "bv*[height<=$q]+ba/b[height<=$q]/b"
            req.addOption("-f", sel)
            req.addOption("--merge-output-format", "mp4")
        }
        YoutubeDL.getInstance().execute(req, t.id) { p, eta, line -> onProgress(t.id, p, eta, line) }

        val out = work.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") && !it.name.endsWith(".temp") }
            ?.maxByOrNull { it.length() }
            ?: throw Exception("ফাইল তৈরি হয়নি")
        val size = out.length()
        val result: Pair<String, String> = if (t.priv) {
            val dir = File(base, "private")
            dir.mkdirs()
            File(dir, ".nomedia").createNewFile()
            val dest = File(dir, out.name)
            out.copyTo(dest, true)
            Pair("Private/" + dest.name, Uri.fromFile(dest).toString())
        } else {
            exportToDownloads(ctx, out, t.folder)
        }
        work.deleteRecursively()
        return HItem(
            out.nameWithoutExtension, t.url, System.currentTimeMillis(), result.second, result.first,
            t.priv, t.audio, t.thumb, size, t.quality
        )
    }

    private fun onProgress(id: String, p: Float, eta: Long, line: String) {
        val spd = speedRe.find(line)?.groupValues?.get(1) ?: ""
        val sz = sizeRe.find(line)?.groupValues?.get(1) ?: ""
        appScope.launch {
            if (cancelled.contains(id)) return@launch
            setT(id) {
                it.copy(
                    status = DlStatus.DOWNLOADING,
                    progress = if (p >= 0f) (p / 100f).coerceIn(0f, 1f) else it.progress,
                    speed = if (spd.isNotEmpty()) spd else it.speed,
                    eta = fmtEta(eta),
                    size = if (sz.isNotEmpty()) sz else it.size,
                    error = ""
                )
            }
            val now = System.currentTimeMillis()
            if (now - lastSave > 3000) { lastSave = now; persist() }
            if (now - lastNotif > 1000) { lastNotif = now; DownloadService.update(app()) }
        }
    }

    private fun complete(id: String, item: HItem) {
        val t = tasks.firstOrNull { it.id == id }
        val done = item.copy(
            title = if (!t?.title.isNullOrBlank()) t!!.title else item.title,
            thumb = t?.thumb ?: item.thumb
        )
        Dl.history = listOf(done) + Dl.history
        saveHistory(prefs, Dl.history)
        tasks.removeAll { it.id == id }
        persist()
        DownloadService.notifyDone(app(), done.title, true)
    }

    // ---------- helpers ----------

    private fun setT(id: String, f: (DlTask) -> DlTask) {
        val i = tasks.indexOfFirst { it.id == id }
        if (i >= 0) tasks[i] = f(tasks[i])
    }

    private fun cleanWork(id: String) {
        try {
            val c = app()
            val base = c.getExternalFilesDir(null) ?: c.filesDir
            File(base, "work_$id").deleteRecursively()
        } catch (_: Throwable) {
        }
    }

    private fun online(): Boolean {
        return try {
            val cm = app().getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val n = cm.activeNetwork ?: return false
            val c = cm.getNetworkCapabilities(n) ?: return false
            c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Throwable) {
            true
        }
    }

    private fun fmtEta(eta: Long): String = when {
        eta <= 0 -> ""
        eta >= 3600 -> "%d:%02d:%02d".format(eta / 3600, (eta % 3600) / 60, eta % 60)
        else -> "%d:%02d".format(eta / 60, eta % 60)
    }

    private fun isFatal(m: String): Boolean = listOf(
        "Unsupported URL", "is not a valid URL", "Video unavailable", "Private video", "Sign in",
        "DRM", "No space left", "ENOSPC", "Requested format is not available", "not available"
    ).any { m.contains(it, ignoreCase = true) }

    private fun friendly(m: String): String = when {
        m.contains("No space left", true) || m.contains("ENOSPC") ->
            "ফোনের স্টোরেজ ভরে গেছে — জায়গা খালি করে Retry দিন"
        m.contains("Unsupported URL", true) -> "এই লিংক সাপোর্টেড নয়"
        m.contains("DRM", true) -> "DRM সুরক্ষিত ভিডিও ডাউনলোড করা যায় না"
        else -> m
    }

    private fun persist() {
        try {
            val arr = JSONArray()
            tasks.forEach { t ->
                arr.put(JSONObject().apply {
                    put("id", t.id); put("url", t.url); put("title", t.title); put("thumb", t.thumb ?: "")
                    put("quality", t.quality); put("audio", t.audio); put("priv", t.priv)
                    put("folder", t.folder); put("createdAt", t.createdAt); put("status", t.status.name)
                    put("progress", t.progress.toDouble()); put("size", t.size)
                    put("retries", t.retries); put("error", t.error); put("userPaused", t.userPaused)
                })
            }
            prefs.edit().putString("tasks", arr.toString()).apply()
        } catch (_: Exception) {
        }
    }

    private fun load() {
        try {
            val arr = JSONArray(prefs.getString("tasks", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val st = runCatching { DlStatus.valueOf(o.optString("status")) }.getOrDefault(DlStatus.WAITING)
                if (st == DlStatus.COMPLETED) continue
                val up = o.optBoolean("userPaused", false)
                // an interrupted download goes back to the queue and resumes; one paused by the user stays paused
                val fixed = when {
                    st == DlStatus.PAUSED && up -> DlStatus.PAUSED
                    st == DlStatus.DOWNLOADING || st == DlStatus.PAUSED -> DlStatus.WAITING
                    else -> st
                }
                tasks.add(
                    DlTask(
                        id = o.optString("id"), url = o.optString("url"), title = o.optString("title"),
                        thumb = o.optString("thumb").ifBlank { null },
                        quality = o.optInt("quality", 720), audio = o.optBoolean("audio"),
                        priv = o.optBoolean("priv"), folder = o.optString("folder", "VideoDownloader"),
                        createdAt = o.optLong("createdAt"), status = fixed,
                        progress = o.optDouble("progress", 0.0).toFloat(), size = o.optString("size"),
                        retries = 0, error = o.optString("error"), userPaused = up && fixed == DlStatus.PAUSED
                    )
                )
            }
        } catch (_: Exception) {
        }
    }
}

/** Foreground service so downloads keep running while the app is in the background. */
class DownloadService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        DownloadManager.init(applicationContext)
        ensureChannel(this)
        try {
            ServiceCompat.startForeground(
                this, NOTIF_ID, build(this),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
            )
        } catch (e: Throwable) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (DownloadManager.runningCount() == 0) stopSelf()
        return START_STICKY
    }

    companion object {
        const val CH = "downloads"
        const val NOTIF_ID = 77

        fun ensureChannel(ctx: Context) {
            if (Build.VERSION.SDK_INT >= 26) {
                val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.createNotificationChannel(NotificationChannel(CH, "Downloads", NotificationManager.IMPORTANCE_LOW))
            }
        }

        fun build(ctx: Context): Notification {
            val act = DownloadManager.tasks.filter {
                it.status == DlStatus.WAITING || it.status == DlStatus.DOWNLOADING || (it.status == DlStatus.PAUSED && !it.userPaused)
            }
            val cur = act.firstOrNull { it.status == DlStatus.DOWNLOADING } ?: act.firstOrNull()
            val open = Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pi = PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val b = NotificationCompat.Builder(ctx, CH)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("ডাউনলোড চলছে (${act.size})")
                .setContentText(cur?.let { if (it.title.isBlank()) it.url else it.title } ?: "")
                .setContentIntent(pi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
            if (cur != null && cur.status == DlStatus.DOWNLOADING) b.setProgress(100, (cur.progress * 100).toInt(), false)
            else b.setProgress(0, 0, true)
            return b.build()
        }

        fun sync(ctx: Context) {
            if (DownloadManager.runningCount() > 0) {
                try {
                    ContextCompat.startForegroundService(ctx, Intent(ctx, DownloadService::class.java))
                } catch (_: Throwable) {
                }
            } else {
                ctx.stopService(Intent(ctx, DownloadService::class.java))
            }
        }

        fun update(ctx: Context) {
            if (DownloadManager.runningCount() == 0) return
            try {
                (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIF_ID, build(ctx))
            } catch (_: Throwable) {
            }
        }

        /** Finished / failed notification. Turned off by the Notifications switch in Settings. */
        fun notifyDone(ctx: Context, title: String, ok: Boolean) {
            try {
                if (!ctx.getSharedPreferences("vd", Context.MODE_PRIVATE).getBoolean("notif", true)) return
                ensureChannel(ctx)
                val open = Intent(ctx, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                val pi = PendingIntent.getActivity(ctx, 1, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                val n = NotificationCompat.Builder(ctx, CH)
                    .setSmallIcon(if (ok) android.R.drawable.stat_sys_download_done else android.R.drawable.stat_notify_error)
                    .setContentTitle(if (ok) "ডাউনলোড সম্পন্ন" else "ডাউনলোড ব্যর্থ")
                    .setContentText(title)
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .build()
                (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                    .notify((System.currentTimeMillis() % 100000).toInt() + 100, n)
            } catch (_: Throwable) {
            }
        }
    }
}
