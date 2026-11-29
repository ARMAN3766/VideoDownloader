package com.example.videodownloader

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ====================== Intro ======================

@Composable
fun IntroScreen(onStart: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Purple, PurpleDark)))
    ) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(120.dp))
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp))
                .background(MaterialTheme.colorScheme.surface)
                .navigationBarsPadding()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)).background(Color.Black),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Default.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp)) }
            Spacer(Modifier.height(16.dp))
            Text("All Videos Download", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("One-click Fast Download", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(20.dp))
            Button(onClick = onStart, shape = RoundedCornerShape(16.dp)) {
                Icon(Icons.Default.ArrowForward, contentDescription = "Start")
            }
        }
    }
}

// ====================== Home ======================

private data class Soc(val name: String, val pkg: String, val web: String, val color: Color, val letter: String)

private val socials = listOf(
    Soc("TikTok", "com.zhiliaoapp.musically", "https://www.tiktok.com", Color.Black, "T"),
    Soc("Instagram", "com.instagram.android", "https://www.instagram.com", Color(0xFFE1306C), "I"),
    Soc("Facebook", "com.facebook.katana", "https://www.facebook.com", Color(0xFF1877F2), "f"),
    Soc("X", "com.twitter.android", "https://x.com", Color.Black, "X"),
    Soc("Pinterest", "com.pinterest", "https://www.pinterest.com", Color(0xFFE60023), "P")
)

@Composable
fun HomeTab(prefs: SharedPreferences, onViewAll: () -> Unit) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    var dupAsk by remember { mutableStateOf(false) }

    fun folder(): String =
        (prefs.getString("folder", "VideoDownloader") ?: "VideoDownloader").ifBlank { "VideoDownloader" }

    fun finish(u: String) {
        prefs.edit().putString("last_used", u).apply()
        Pv.clearAll(prefs)
    }

    fun enqueueNow() {
        val u = Pv.url.trim()
        // link searched -> use the chosen options; not searched yet -> use the saved defaults
        val q = if (Pv.ready) Pv.quality else prefs.getInt("default_quality", 720)
        val a = if (Pv.ready) Pv.audio else prefs.getBoolean("default_audio", false)
        DownloadManager.enqueue(u, q, a, Pv.priv, Pv.title, Pv.thumb, folder())
        finish(u)
        Pv.msg = "Added to Downloads queue"
    }

    fun downloadImg() {
        val u = Pv.url.trim()
        Pv.msg = "Downloading image..."
        appScope.launch {
            val m = withContext(Dispatchers.IO) {
                try {
                    downloadImage(ctx.applicationContext, u)
                } catch (e: Exception) {
                    "Failed: " + (e.message ?: "unknown").take(120)
                }
            }
            Pv.msg = m
        }
        finish(u)
    }

    fun startDownload() {
        val u = Pv.url.trim()
        if (u.isBlank()) return
        if (isImageUrl(u)) {
            downloadImg()
        } else if (DownloadManager.isDuplicate(u)) {
            dupAsk = true
        } else {
            enqueueNow()
        }
    }

    LaunchedEffect(Unit) {
        Pv.applyDefaults(prefs)
        if (Pv.url.isBlank()) {
            val t = clip.getText()?.text?.trim() ?: ""
            if (t.startsWith("http") && t != prefs.getString("last_used", "")) Pv.url = t
        }
    }
    LaunchedEffect(Auto.url) {
        Auto.url?.let { u ->
            Pv.url = u
            Auto.url = null
        }
    }
    // search the link automatically a moment after it is pasted
    LaunchedEffect(Pv.url) {
        val u = Pv.url.trim()
        Pv.clearResult()
        if (u.startsWith("http")) {
            delay(700)
            Pv.search(u)
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                .background(Brush.verticalGradient(listOf(Purple, PurpleDark)))
                .statusBarsPadding()
                .padding(16.dp)
        ) {
            Column {
                Text("Video Downloader", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Download from any platform instantly", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(30.dp))
                        .background(Color.White)
                        .padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Link, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    BasicTextField(
                        value = Pv.url,
                        onValueChange = { Pv.url = it.trim() },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.Black, fontSize = 14.sp),
                        cursorBrush = SolidColor(Purple),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            Box {
                                if (Pv.url.isEmpty()) Text("Paste your link here or auto-detect", color = Color.Gray, fontSize = 14.sp)
                                inner()
                            }
                        }
                    )
                    if (Pv.url.isEmpty()) {
                        IconButton(onClick = { clip.getText()?.text?.let { Pv.url = it.trim() } }) {
                            Icon(Icons.Default.ContentPaste, contentDescription = "Paste", tint = Color.Gray)
                        }
                    } else {
                        IconButton(onClick = { Pv.clearAll(prefs) }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear", tint = Color.Gray)
                        }
                    }
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Purple)
                            .clickable(enabled = Pv.url.isNotBlank()) { startDownload() },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Default.Download, contentDescription = "Download", tint = Color.White) }
                }
                Spacer(Modifier.height(6.dp))
                Text("Reminder: Respect creators' work and intellectual property rights.", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                Spacer(Modifier.height(14.dp))
                Text("Open Social App to Copy Link", color = Color.White, fontSize = 12.sp)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    socials.forEach { s ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable {
                                val i = ctx.packageManager.getLaunchIntentForPackage(s.pkg)
                                    ?: Intent(Intent.ACTION_VIEW, Uri.parse(s.web))
                                try { ctx.startActivity(i) } catch (_: Exception) {}
                            }
                        ) {
                            Box(
                                Modifier.size(46.dp).clip(CircleShape).background(s.color),
                                contentAlignment = Alignment.Center
                            ) { Text(s.letter, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp) }
                            Text(s.name, color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp)
                        }
                    }
                }
            }
        }

        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (Pv.msg.isNotEmpty()) Text(Pv.msg, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)

            if (Pv.busy) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Searching video...")
                }
            }
            if (Pv.error.isNotEmpty()) Text(Pv.error, style = MaterialTheme.typography.bodySmall)

            if (Pv.ready) {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (Pv.thumb != null) {
                            AsyncImage(
                                model = Pv.thumb,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(14.dp))
                            )
                        }
                        if (Pv.title.isNotEmpty()) Text(Pv.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (!Pv.isImage) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = !Pv.audio, onClick = { Pv.audio = false }, label = { Text("Video") })
                                FilterChip(selected = Pv.audio, onClick = { Pv.audio = true }, label = { Text("Audio only (MP3)") })
                            }
                            if (!Pv.audio) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(360, 480, 720, 1080, 0).forEach { q ->
                                        FilterChip(
                                            selected = Pv.quality == q,
                                            onClick = { Pv.quality = q },
                                            label = { Text(if (q == 0) "Best" else "${q}p") }
                                        )
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Private folder", modifier = Modifier.weight(1f))
                                Switch(checked = Pv.priv, onCheckedChange = { Pv.priv = it })
                            }
                        }
                        Button(
                            onClick = { startDownload() },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp)
                        ) { Text(if (Pv.isImage) "Download image" else "Download") }
                    }
                }
            }

            if (Dl.history.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Recently Download", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    TextButton(onClick = onViewAll) { Text("View all") }
                }
                Dl.history.take(3).forEach { h ->
                    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Thumb(h.thumb)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(h.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    listOf(fmtBytes(h.size), qLabel(h.quality, h.audio)).filter { it.isNotEmpty() }.joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }

            Button(
                enabled = Pv.url.isNotBlank(),
                onClick = { startDownload() },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(26.dp)
            ) { Text("Download") }
            Text(
                "DRM বা পেওয়ালের ভেতরের ভিডিও ডাউনলোড হবে না। শুধু যে কনটেন্ট সংরক্ষণের অধিকার আপনার আছে সেটিই ডাউনলোড করুন।",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }

    if (dupAsk) {
        AlertDialog(
            onDismissRequest = { dupAsk = false },
            title = { Text("লিংকটি আগে থেকেই আছে") },
            text = { Text("এই লিংক ইতিমধ্যে ডাউনলোড হয়েছে বা কিউতে আছে। আবার যোগ করবে?") },
            confirmButton = {
                TextButton(onClick = {
                    dupAsk = false
                    enqueueNow()
                }) { Text("তবুও যোগ করুন") }
            },
            dismissButton = { TextButton(onClick = { dupAsk = false }) { Text("বাতিল") } }
        )
    }
}

// ====================== Downloads ======================

private data class Entry(val time: Long, val task: DlTask?, val item: HItem?)

@Composable
fun PillTabs(labels: List<String>, sel: Int, onSel: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(4.dp)
    ) {
        labels.forEachIndexed { i, l ->
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (i == sel) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .clickable { onSel(i) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    l,
                    color = if (i == sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun DownloadsTab(prefs: SharedPreferences) {
    val ctx = LocalContext.current
    var tab by remember { mutableStateOf(0) }
    var play by remember { mutableStateOf<HItem?>(null) }
    var del by remember { mutableStateOf<HItem?>(null) }
    var menuFor by remember { mutableStateOf<HItem?>(null) }
    var cancelAsk by remember { mutableStateOf<DlTask?>(null) }
    var clearAsk by remember { mutableStateOf(0) }
    var topMenu by remember { mutableStateOf(false) }
    val dayFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
    val timeFmt = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }

    val tasks = DownloadManager.tasks.toList()
    val entries = (tasks.map { Entry(it.createdAt, it, null) } + Dl.history.map { Entry(it.time, null, it) })
        .sortedByDescending { it.time }
    val shown = when (tab) {
        1 -> entries.filter { it.item != null }
        2 -> entries.filter { e -> e.task != null && (e.task.status == DlStatus.FAILED || e.task.status == DlStatus.CANCELLED) }
        else -> entries
    }
    val rows = ArrayList<Any>()
    var last = ""
    shown.forEach { e ->
        val d = dayFmt.format(Date(e.time))
        if (d != last) {
            rows.add(d)
            last = d
        }
        rows.add(e)
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Downloads", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Box {
                IconButton(onClick = { topMenu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Menu") }
                DropdownMenu(expanded = topMenu, onDismissRequest = { topMenu = false }) {
                    DropdownMenuItem(text = { Text("Clear history") }, onClick = { topMenu = false; clearAsk = 1 })
                    DropdownMenuItem(text = { Text("Clear + delete files") }, onClick = { topMenu = false; clearAsk = 2 })
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        PillTabs(listOf("All", "Complete", "Failed"), tab) { tab = it }
        Spacer(Modifier.height(8.dp))
        if (shown.isEmpty()) Text("কিছু নেই", modifier = Modifier.padding(top = 16.dp))

        LazyColumn(Modifier.weight(1f)) {
            items(rows) { r ->
                if (r is String) {
                    Text(r, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                } else if (r is Entry) {
                    if (r.task != null) {
                        val t = r.task
                        TaskCard(
                            t = t,
                            onCancel = { cancelAsk = t },
                            onRetry = { DownloadManager.retry(t.id) },
                            onRemove = { DownloadManager.remove(t.id) }
                        )
                    } else if (r.item != null) {
                        val h = r.item
                        Card(Modifier.fillMaxWidth().padding(vertical = 4.dp), shape = RoundedCornerShape(16.dp)) {
                            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Thumb(h.thumb)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(h.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        listOf(fmtBytes(h.size), qLabel(h.quality, h.audio), timeFmt.format(Date(h.time)), if (h.priv) "Private" else "")
                                            .filter { it.isNotEmpty() }.joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Box {
                                    IconButton(onClick = { menuFor = h }) { Icon(Icons.Default.MoreVert, contentDescription = "Options") }
                                    DropdownMenu(expanded = menuFor == h, onDismissRequest = { menuFor = null }) {
                                        DropdownMenuItem(text = { Text("Play") }, onClick = { menuFor = null; play = h })
                                        DropdownMenuItem(text = { Text("Share") }, onClick = { menuFor = null; shareItem(ctx, h) })
                                        DropdownMenuItem(text = { Text("Download again") }, onClick = {
                                            menuFor = null
                                            val folder = (prefs.getString("folder", "VideoDownloader") ?: "VideoDownloader").ifBlank { "VideoDownloader" }
                                            DownloadManager.enqueue(h.url, h.quality, h.audio, h.priv, h.title, h.thumb, folder)
                                            tab = 0
                                        })
                                        DropdownMenuItem(
                                            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                                            onClick = { menuFor = null; del = h }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    play?.let { h -> PlayerDialog(h) { play = null } }

    cancelAsk?.let { t ->
        AlertDialog(
            onDismissRequest = { cancelAsk = null },
            title = { Text("ডাউনলোড বাতিল করবে?") },
            text = { Text(t.title.ifBlank { t.url }) },
            confirmButton = {
                TextButton(onClick = {
                    DownloadManager.cancel(t.id)
                    cancelAsk = null
                }) { Text("হ্যাঁ, বাতিল", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { cancelAsk = null }) { Text("না") } }
        )
    }

    if (clearAsk != 0) {
        val withFiles = clearAsk == 2
        AlertDialog(
            onDismissRequest = { clearAsk = 0 },
            title = { Text(if (withFiles) "ফাইলসহ মুছবে?" else "হিস্টরি মুছবে?") },
            text = {
                Text(if (withFiles) "তালিকা এবং ডাউনলোড করা সব ফাইল ফোন থেকে মুছে যাবে।" else "শুধু তালিকা মুছবে, ফাইল ফোনে থাকবে।")
            },
            confirmButton = {
                TextButton(onClick = {
                    if (withFiles) Dl.history.forEach { deleteItemFile(ctx, it) }
                    Dl.history = emptyList()
                    saveHistory(prefs, emptyList())
                    clearAsk = 0
                }) { Text("হ্যাঁ, মুছুন", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { clearAsk = 0 }) { Text("বাতিল") } }
        )
    }

    del?.let { h ->
        AlertDialog(
            onDismissRequest = { del = null },
            title = { Text("মুছে ফেলবে?") },
            text = { Text(h.title) },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        Dl.history = Dl.history.filter { it != h }
                        saveHistory(prefs, Dl.history)
                        del = null
                    }) { Text("শুধু এন্ট্রি") }
                    TextButton(onClick = {
                        deleteItemFile(ctx, h)
                        Dl.history = Dl.history.filter { it != h }
                        saveHistory(prefs, Dl.history)
                        del = null
                    }) { Text("ফাইলসহ মুছুন", color = MaterialTheme.colorScheme.error) }
                }
            },
            dismissButton = { TextButton(onClick = { del = null }) { Text("বাতিল") } }
        )
    }
}

// ====================== Pieces ======================

@Composable
fun Thumb(url: String?) {
    Box(
        Modifier
            .size(96.dp, 64.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/** Circular progress tied to the real download percentage. */
@Composable
fun RingProgress(progress: Float) {
    val p by animateFloatAsState(targetValue = progress.coerceIn(0f, 1f), label = "ring")
    Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(progress = p, modifier = Modifier.fillMaxSize(), strokeWidth = 4.dp)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(13.dp))
            Text("${(p * 100).toInt()}%", fontSize = 9.sp)
        }
    }
}

@Composable
fun TaskCard(t: DlTask, onCancel: () -> Unit, onRetry: () -> Unit, onRemove: () -> Unit) {
    val statusName = when (t.status) {
        DlStatus.WAITING -> "Waiting"
        DlStatus.DOWNLOADING -> "Downloading"
        DlStatus.PAUSED -> "Paused"
        DlStatus.COMPLETED -> "Completed"
        DlStatus.FAILED -> "Failed"
        DlStatus.CANCELLED -> "Cancelled"
    }
    val line = buildList {
        add(statusName)
        if (t.status == DlStatus.DOWNLOADING) {
            if (t.speed.isNotEmpty()) add(t.speed)
            if (t.eta.isNotEmpty()) add("ETA ${t.eta}")
        }
    }.joinToString(" • ")
    val active = t.status == DlStatus.WAITING || t.status == DlStatus.DOWNLOADING || t.status == DlStatus.PAUSED
    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp), shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Thumb(t.thumb)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(t.title.ifBlank { t.url }, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                Text(
                    listOf(qLabel(t.quality, t.audio), t.size).filter { it.isNotEmpty() }.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    line,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (t.status == DlStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
                if (t.error.isNotBlank() && (t.status == DlStatus.FAILED || t.status == DlStatus.PAUSED)) {
                    Text(t.error, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.width(6.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (active) {
                    RingProgress(t.progress)
                    IconButton(onClick = onCancel) { Icon(Icons.Default.Close, contentDescription = "Cancel") }
                } else {
                    IconButton(onClick = onRetry) { Icon(Icons.Default.Refresh, contentDescription = "Retry") }
                    IconButton(onClick = onRemove) { Icon(Icons.Default.Delete, contentDescription = "Remove") }
                }
            }
        }
    }
}

fun shareItem(ctx: Context, h: HItem) {
    try {
        var uri = Uri.parse(h.uri)
        if (uri.scheme == "file") {
            val f = File(uri.path ?: "")
            uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
        }
        val mime = ctx.contentResolver.getType(uri) ?: (if (h.audio) "audio/*" else "video/*")
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, h.title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        Toast.makeText(ctx, "শেয়ার করা যায়নি (ফাইল মুছে গেছে?)", Toast.LENGTH_LONG).show()
    }
}

@Composable
fun PlayerDialog(h: HItem, onClose: () -> Unit) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn)
    ) {
        Surface(shape = MaterialTheme.shapes.medium) {
            Column(Modifier.padding(8.dp)) {
                AndroidView(
                    factory = { c ->
                        VideoView(c).apply {
                            val mc = MediaController(c)
                            mc.setAnchorView(this)
                            setMediaController(mc)
                            setVideoURI(Uri.parse(h.uri))
                            start()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(280.dp)
                )
                TextButton(onClick = onClose) { Text("Close") }
            }
        }
    }
}
