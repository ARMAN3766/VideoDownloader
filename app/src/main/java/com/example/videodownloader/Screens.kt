package com.example.videodownloader

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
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

// ====================== helpers ======================

fun parseSize(s: String): Long {
    val m = Regex("""([\d.]+)\s?([KMGT]?)i?B""").find(s) ?: return 0L
    val v = m.groupValues[1].toDoubleOrNull() ?: return 0L
    val mult = when (m.groupValues[2]) {
        "K" -> 1024.0
        "M" -> 1048576.0
        "G" -> 1073741824.0
        "T" -> 1099511627776.0
        else -> 1.0
    }
    return (v * mult).toLong()
}

fun etaFmt(s: String): String {
    if (s.isBlank()) return "--:--:--"
    val p = s.split(":").map { it.toIntOrNull() ?: 0 }
    val sec = p.getOrElse(p.size - 1) { 0 }
    val min = p.getOrElse(p.size - 2) { 0 }
    val hr = p.getOrElse(p.size - 3) { 0 }
    return "%02d:%02d:%02d".format(hr, min, sec)
}

// ====================== Intro ======================

@Composable
fun IntroScreen(onStart: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            AppLogo(150.dp)
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp))
                .background(CardBg)
                .navigationBarsPadding()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("All Videos Download", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(tr("One-click Fast Download", "এক ক্লিকে দ্রুত ডাউনলোড"), style = MaterialTheme.typography.bodyMedium)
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
fun HomeTab(prefs: SharedPreferences, onViewAll: () -> Unit, onSettings: () -> Unit) {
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
        Pv.msg = tr("Added to Downloads queue", "ডাউনলোড কিউতে যোগ হয়েছে")
    }

    fun downloadImg() {
        val u = Pv.url.trim()
        Pv.msg = tr("Downloading image...", "ছবি ডাউনলোড হচ্ছে...")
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
                .background(Brush.verticalGradient(listOf(Accent.primary, Color(0xFF2A1070))))
                .statusBarsPadding()
                .padding(16.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppLogo(46.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Video Downloader", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(tr("Download from any platform instantly", "যেকোনো প্ল্যাটফর্ম থেকে তাৎক্ষণিক ডাউনলোড"), color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Color.White) }
                }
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
                        cursorBrush = SolidColor(Accent.primary),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            Box {
                                if (Pv.url.isEmpty()) Text(tr("Paste your link here or auto-detect", "লিংক এখানে Paste করুন"), color = Color.Gray, fontSize = 14.sp)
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
                            .background(Accent.primary)
                            .clickable(enabled = Pv.url.isNotBlank()) { startDownload() },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Default.Download, contentDescription = "Download", tint = Color.White) }
                }
                Spacer(Modifier.height(6.dp))
                Text("Reminder: Respect creators' work and intellectual property rights.", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                Spacer(Modifier.height(14.dp))
                Text(tr("Open Social App to Copy Link", "লিংক কপি করতে সোশ্যাল অ্যাপ খুলুন"), color = Color.White, fontSize = 12.sp)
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
            if (Pv.msg.isNotEmpty()) Text(Pv.msg, color = Accent.primary, style = MaterialTheme.typography.bodyMedium)

            if (Pv.busy) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(tr("Searching video...", "ভিডিও খোঁজা হচ্ছে..."))
                }
            }
            if (Pv.error.isNotEmpty()) Text(Pv.error, style = MaterialTheme.typography.bodySmall)

            if (Pv.ready) {
                DCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    TextButton(onClick = onViewAll) { Text(tr("View all", "সব দেখুন")) }
                }
                Dl.history.take(3).forEach { h ->
                    DCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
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

// ====================== Downloads (Downloading / Completed / Failed) ======================

@Composable
fun DCard(content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardBg),
        border = BorderStroke(1.dp, Accent.primary.copy(alpha = 0.45f))
    ) { Box(Modifier.padding(12.dp)) { content() } }
}

@Composable
fun Pill(text: String, bg: Color) {
    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(bg).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun RoundBtn(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Accent.primary.copy(alpha = 0.25f))
            .border(1.5.dp, Accent.primary, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
fun Kebab(expanded: Boolean, onToggle: (Boolean) -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box {
        IconButton(onClick = { onToggle(true) }, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.MoreVert, contentDescription = "Options")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { onToggle(false) }, content = content)
    }
}

@Composable
fun Banner(startEmoji: String, title: String, sub: String, bg: Color, line: Color, endEmoji: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .border(1.dp, line, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(startEmoji, fontSize = 28.sp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(sub, style = MaterialTheme.typography.bodySmall)
        }
        Text(endEmoji, fontSize = 32.sp)
    }
}

@Composable
fun TabBtn(label: String, icon: ImageVector, count: Int, selected: Boolean, badge: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (selected) Brush.verticalGradient(listOf(Accent.primary, Accent.primary.copy(alpha = 0.6f)))
                else Brush.verticalGradient(listOf(CardBg, CardBg))
            )
            .border(1.dp, Accent.primary.copy(alpha = if (selected) 1f else 0.35f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp)
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = Color.White)
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        if (count > 0) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(end = 6.dp, top = 0.dp).size(22.dp).clip(CircleShape).background(badge),
                contentAlignment = Alignment.Center
            ) { Text("$count", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
fun DownloadsTab(prefs: SharedPreferences, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    var tab by remember { mutableStateOf(0) }
    var play by remember { mutableStateOf<HItem?>(null) }
    var del by remember { mutableStateOf<HItem?>(null) }
    var menuItem by remember { mutableStateOf<HItem?>(null) }
    var menuTask by remember { mutableStateOf<String?>(null) }
    var cancelAsk by remember { mutableStateOf<DlTask?>(null) }
    var clearAsk by remember { mutableStateOf(false) }

    val tasks = DownloadManager.tasks.toList()
    val active = tasks.filter { it.status == DlStatus.WAITING || it.status == DlStatus.DOWNLOADING || it.status == DlStatus.PAUSED }
    val failed = tasks.filter { it.status == DlStatus.FAILED || it.status == DlStatus.CANCELLED }
    val green = Color(0xFF1F9D55)
    val red = Color(0xFFE5484D)

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppLogo(52.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Video Downloader", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Download • Watch • Enjoy", style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, contentDescription = "Settings") }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TabBtn(tr("Downloading", "ডাউনলোডিং"), Icons.Default.Download, active.size, tab == 0, red, Modifier.weight(1f)) { tab = 0 }
            TabBtn(tr("Completed", "সম্পন্ন"), Icons.Default.CheckCircle, Dl.history.size, tab == 1, red, Modifier.weight(1f)) { tab = 1 }
            TabBtn(tr("Failed", "ব্যর্থ"), Icons.Default.Warning, failed.size, tab == 2, red, Modifier.weight(1f)) { tab = 2 }
        }
        Spacer(Modifier.height(12.dp))
        when (tab) {
            0 -> if (active.isEmpty()) {
                Banner("⚡", tr("No active downloads", "কোনো চলমান ডাউনলোড নেই"), tr("Paste a link on Home to start.", "Home এ লিংক Paste করে শুরু করুন।"), Accent.primary.copy(alpha = 0.18f), Accent.primary, "🚀")
            } else {
                Banner("⚡", tr("Downloading... ${active.size} Files", "ডাউনলোড হচ্ছে... ${active.size} টি ফাইল"), tr("Please wait, it will be completed soon.", "অপেক্ষা করুন, শীঘ্রই শেষ হবে।"), Accent.primary.copy(alpha = 0.18f), Accent.primary, "🚀")
            }
            1 -> if (Dl.history.isEmpty()) {
                Banner("📂", tr("No completed downloads yet", "এখনো কোনো ডাউনলোড সম্পন্ন হয়নি"), "", Accent.primary.copy(alpha = 0.18f), Accent.primary, "")
            } else {
                Banner("✅", tr("Download Complete!", "ডাউনলোড সম্পন্ন!"), tr("Your files are ready to watch.", "আপনার ফাইল দেখার জন্য প্রস্তুত।"), green.copy(alpha = 0.22f), green, "🎉")
            }
            else -> if (failed.isEmpty()) {
                Banner("👍", tr("No failed downloads", "কোনো ব্যর্থ ডাউনলোড নেই"), "", Accent.primary.copy(alpha = 0.18f), Accent.primary, "")
            } else {
                Banner("⚠️", tr("${failed.size} download(s) did not finish", "${failed.size} টি ডাউনলোড সম্পন্ন হয়নি"), tr("Tap retry to try again.", "আবার চেষ্টা করতে Retry চাপুন।"), red.copy(alpha = 0.2f), red, "")
            }
        }
        Spacer(Modifier.height(6.dp))

        LazyColumn(Modifier.weight(1f)) {
            when (tab) {
                0 -> items(active, key = { it.id }) { t ->
                    val p by animateFloatAsState(targetValue = t.progress.coerceIn(0f, 1f), label = "p")
                    val total = parseSize(t.size)
                    val sizeLine = if (total > 0) fmtBytes((total * t.progress).toLong()) + " / " + fmtBytes(total) else t.size
                    val statusName = when {
                        t.userPaused -> "Paused"
                        t.status == DlStatus.WAITING -> "Waiting"
                        t.status == DlStatus.PAUSED -> "Retrying"
                        else -> "Downloading"
                    }
                    DCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Thumb(t.thumb)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(t.title.ifBlank { t.url }, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                                    Kebab(menuTask == t.id, { menuTask = if (it) t.id else null }) {
                                        if (t.userPaused) DropdownMenuItem(text = { Text("Resume") }, onClick = { menuTask = null; DownloadManager.resume(t.id) })
                                        else DropdownMenuItem(text = { Text("Pause") }, onClick = { menuTask = null; DownloadManager.pause(t.id) })
                                        DropdownMenuItem(text = { Text("Cancel", color = MaterialTheme.colorScheme.error) }, onClick = { menuTask = null; cancelAsk = t })
                                    }
                                }
                                Text(
                                    if (t.status == DlStatus.DOWNLOADING && !t.userPaused) sizeLine
                                    else statusName + (if (sizeLine.isNotEmpty()) " • $sizeLine" else ""),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    LinearProgressIndicator(progress = p, modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)))
                                    Spacer(Modifier.width(8.dp))
                                    Pill("${(p * 100).toInt()}%", Accent.primary.copy(alpha = 0.4f))
                                    Spacer(Modifier.width(6.dp))
                                    RoundBtn(onClick = { if (t.userPaused) DownloadManager.resume(t.id) else DownloadManager.pause(t.id) }) {
                                        Icon(if (t.userPaused) Icons.Default.PlayArrow else Icons.Default.Pause, contentDescription = "Pause or resume")
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                if (t.status == DlStatus.DOWNLOADING && !t.userPaused) {
                                    Text("⚡ " + (t.speed.ifBlank { "--" }) + "   |   ⏱ " + etaFmt(t.eta), style = MaterialTheme.typography.bodySmall)
                                } else if (t.error.isNotBlank()) {
                                    Text(t.error, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
                1 -> items(Dl.history) { h ->
                    DCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Thumb(h.thumb)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(h.title, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                                    Kebab(menuItem == h, { menuItem = if (it) h else null }) {
                                        DropdownMenuItem(text = { Text("Download again") }, onClick = {
                                            menuItem = null
                                            val folder = (prefs.getString("folder", "VideoDownloader") ?: "VideoDownloader").ifBlank { "VideoDownloader" }
                                            DownloadManager.enqueue(h.url, h.quality, h.audio, h.priv, h.title, h.thumb, folder)
                                            tab = 0
                                        })
                                        DropdownMenuItem(text = { Text("Delete", color = MaterialTheme.colorScheme.error) }, onClick = { menuItem = null; del = h })
                                    }
                                }
                                Text(
                                    listOf(fmtBytes(h.size), qLabel(h.quality, h.audio), if (h.priv) "Private" else "").filter { it.isNotEmpty() }.joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Spacer(Modifier.height(6.dp))
                                Pill("✔ Completed", green)
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                RoundBtn(onClick = { play = h }) { Icon(Icons.Default.PlayArrow, contentDescription = "Play") }
                                Text("Play", fontSize = 11.sp)
                            }
                            Spacer(Modifier.width(6.dp))
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                RoundBtn(onClick = { shareItem(ctx, h) }) { Icon(Icons.Default.Share, contentDescription = "Share") }
                                Text("Share", fontSize = 11.sp)
                            }
                        }
                    }
                }
                else -> items(failed, key = { it.id }) { t ->
                    DCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Thumb(t.thumb)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(t.title.ifBlank { t.url }, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(4.dp))
                                Pill(if (t.status == DlStatus.CANCELLED) "Cancelled" else "Failed", red)
                                if (t.error.isNotBlank()) Text(t.error, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                RoundBtn(onClick = { DownloadManager.retry(t.id) }) { Icon(Icons.Default.Refresh, contentDescription = "Retry") }
                                Text("Retry", fontSize = 11.sp)
                            }
                            Spacer(Modifier.width(6.dp))
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                RoundBtn(onClick = { DownloadManager.remove(t.id) }) { Icon(Icons.Default.Delete, contentDescription = "Remove") }
                                Text("Remove", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }

        if (tab == 1 && Dl.history.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = { clearAsk = true },
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Icon(Icons.Default.Delete, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(tr("Clear All", "সব মুছুন"))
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

    if (clearAsk) {
        AlertDialog(
            onDismissRequest = { clearAsk = false },
            title = { Text("হিস্টরি মুছবেন?") },
            text = { Text("শুধু তালিকা মুছলে ফাইল ফোনে থাকবে। ফাইলসহ মুছলে ডাউনলোড করা ফাইলও ফোন থেকে মুছে যাবে।") },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        Dl.history = emptyList()
                        saveHistory(prefs, emptyList())
                        clearAsk = false
                    }) { Text("শুধু তালিকা") }
                    TextButton(onClick = {
                        Dl.history.forEach { deleteItemFile(ctx, it) }
                        Dl.history = emptyList()
                        saveHistory(prefs, emptyList())
                        clearAsk = false
                    }) { Text("ফাইলসহ", color = MaterialTheme.colorScheme.error) }
                }
            },
            dismissButton = { TextButton(onClick = { clearAsk = false }) { Text("বাতিল") } }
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
            .size(88.dp, 88.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF2A1F66))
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
