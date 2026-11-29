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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------- Download tab ----------

@Composable
fun DownloadTab(prefs: SharedPreferences) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    var priv by remember { mutableStateOf(prefs.getBoolean("priv_default", false)) }
    var mode by remember { mutableStateOf(0) } // 0=ভিডিও, 1=ছবি
    var imgUrl by remember { mutableStateOf("") }
    var imgBusy by remember { mutableStateOf(false) }
    var imgMsg by remember { mutableStateOf("") }
    var dupAsk by remember { mutableStateOf(false) }

    fun enqueueNow() {
        val folder = (prefs.getString("folder", "VideoDownloader") ?: "VideoDownloader").ifBlank { "VideoDownloader" }
        DownloadManager.enqueue(Dl.url, Dl.quality, Dl.audio, priv, Dl.title, Dl.thumb, folder)
        // input is cleared at once so the next link can be pasted immediately
        Dl.url = ""
        Dl.title = ""
        Dl.thumb = null
        Dl.status = "কিউতে যোগ হয়েছে — History › Downloads এ দেখুন"
    }

    fun tryEnqueue() {
        if (Dl.url.isBlank()) return
        if (DownloadManager.isDuplicate(Dl.url)) dupAsk = true else enqueueNow()
    }

    // ভাসমান বাটন থেকে আসা লিংক কিউতে যোগ হবে
    LaunchedEffect(Auto.url) {
        Auto.url?.let { u ->
            Dl.url = u
            Auto.url = null
            tryEnqueue()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Video Downloader", style = MaterialTheme.typography.headlineSmall)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { Text("ভিডিও") })
            FilterChip(selected = mode == 1, onClick = { mode = 1 }, label = { Text("ছবি") })
        }

        if (mode == 1) {
            // ---------- ছবি ডাউনলোড মোড ----------
            OutlinedTextField(
                value = imgUrl,
                onValueChange = { imgUrl = it.trim() },
                label = { Text("ছবির লিংক Paste করো") },
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { clip.getText()?.text?.let { imgUrl = it.trim() } }) { Text("Paste") }
                OutlinedButton(onClick = {
                    imgUrl = ""
                    imgMsg = ""
                }) { Text("Clear") }
            }
            Button(
                enabled = !imgBusy && imgUrl.isNotBlank(),
                onClick = {
                    imgBusy = true
                    imgMsg = "ছবি ডাউনলোড হচ্ছে..."
                    appScope.launch {
                        imgMsg = withContext(Dispatchers.IO) {
                            try {
                                downloadImage(ctx.applicationContext, imgUrl)
                            } catch (e: Exception) {
                                "ব্যর্থ: " + (e.message ?: "unknown").take(200)
                            }
                        }
                        imgBusy = false
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("ছবি ডাউনলোড") }
            if (imgMsg.isNotEmpty()) Text(imgMsg)
            Text(
                "ছবি গ্যালারির Pictures/VideoDownloader ফোল্ডারে সেভ হবে।",
                style = MaterialTheme.typography.bodySmall
            )
        } else {
            // ---------- ভিডিও ডাউনলোড মোড ----------
            OutlinedTextField(
                value = Dl.url,
                onValueChange = { Dl.url = it.trim() },
                label = { Text("Paste link") },
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { clip.getText()?.text?.let { Dl.url = it.trim() } }) { Text("Paste") }
                OutlinedButton(
                    enabled = !Dl.infoBusy && Dl.url.isNotBlank(),
                    onClick = { fetchInfo() }
                ) { Text("Preview") }
                OutlinedButton(onClick = {
                    Dl.url = ""
                    Dl.title = ""
                    Dl.thumb = null
                    Dl.status = ""
                }) { Text("Clear") }
            }
            if (Dl.thumb != null) {
                AsyncImage(
                    model = Dl.thumb,
                    contentDescription = null,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (Dl.title.isNotEmpty()) Text(Dl.title, style = MaterialTheme.typography.titleMedium)

            Text("Quality")
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(360, 480, 720, 1080, 0).forEach { q ->
                    FilterChip(
                        selected = Dl.quality == q,
                        onClick = { Dl.quality = q },
                        label = { Text(if (q == 0) "Original" else "${q}p") }
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Audio only (MP3)", modifier = Modifier.weight(1f))
                Switch(checked = Dl.audio, onCheckedChange = { Dl.audio = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Private folder", modifier = Modifier.weight(1f))
                Switch(checked = priv, onCheckedChange = { priv = it })
            }
            // never disabled by another running download
            Button(
                enabled = Dl.url.isNotBlank(),
                onClick = { tryEnqueue() },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Download") }
            if (Dl.status.isNotEmpty()) Text(Dl.status)
            val n = DownloadManager.activeCount()
            if (n > 0) Text("কিউতে এখন $n টি ডাউনলোড আছে", style = MaterialTheme.typography.bodySmall)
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

// ---------- History tab: Downloads + Completed ----------

@Composable
fun HistoryTab(prefs: SharedPreferences) {
    val ctx = LocalContext.current
    var sec by remember { mutableStateOf(0) } // 0 = Downloads, 1 = Completed
    var play by remember { mutableStateOf<HItem?>(null) }
    var del by remember { mutableStateOf<HItem?>(null) }
    var cancelAsk by remember { mutableStateOf<DlTask?>(null) }
    var clearAsk by remember { mutableStateOf(0) } // 1 = list only, 2 = list + files
    val fmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }
    val tasks = DownloadManager.tasks.toList()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp)
    ) {
        Text("History", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = sec == 0, onClick = { sec = 0 }, label = { Text("Downloads (${tasks.size})") })
            FilterChip(selected = sec == 1, onClick = { sec = 1 }, label = { Text("Completed (${Dl.history.size})") })
        }
        Spacer(Modifier.height(8.dp))

        if (sec == 0) {
            if (tasks.isEmpty()) Text("কোনো চলমান ডাউনলোড নেই")
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(tasks, key = { it.id }) { t ->
                    TaskCard(
                        t = t,
                        onCancel = { cancelAsk = t },
                        onRetry = { DownloadManager.retry(t.id) },
                        onRemove = { DownloadManager.remove(t.id) }
                    )
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { clearAsk = 1 }) { Text("Clear history") }
                OutlinedButton(onClick = { clearAsk = 2 }) { Text("Clear + delete files") }
            }
            Spacer(Modifier.height(8.dp))
            if (Dl.history.isEmpty()) Text("কিছু নেই")
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(Dl.history) { h ->
                    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Thumb(h.thumb)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(h.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        fmt.format(Date(h.time)),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        listOf(fmtBytes(h.size), qLabel(h.quality, h.audio), if (h.priv) "Private" else "Downloads")
                                            .filter { it.isNotEmpty() }.joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                                IconButton(onClick = { play = h }) { Icon(Icons.Default.PlayArrow, contentDescription = "Play") }
                                IconButton(onClick = { shareItem(ctx, h) }) { Icon(Icons.Default.Share, contentDescription = "Share") }
                                IconButton(onClick = {
                                    val folder = (prefs.getString("folder", "VideoDownloader") ?: "VideoDownloader").ifBlank { "VideoDownloader" }
                                    DownloadManager.enqueue(h.url, h.quality, h.audio, h.priv, h.title, h.thumb, folder)
                                    sec = 0
                                }) { Icon(Icons.Default.Refresh, contentDescription = "Download again") }
                                IconButton(onClick = { del = h }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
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

    // প্রতিটি আইটেমের ডিলিট কনফার্মেশন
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

// ---------- Pieces ----------

@Composable
fun Thumb(url: String?) {
    Box(
        Modifier
            .size(96.dp, 54.dp)
            .clip(RoundedCornerShape(8.dp))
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

/** Circular progress tied to the real download percentage, logo + percent in the centre. */
@Composable
fun RingProgress(progress: Float) {
    val p by animateFloatAsState(targetValue = progress.coerceIn(0f, 1f), label = "ring")
    Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(progress = p, modifier = Modifier.fillMaxSize(), strokeWidth = 4.dp)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(14.dp))
            Text("${(p * 100).toInt()}%", fontSize = 10.sp)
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
            add("${(t.progress * 100).toInt()}%")
            if (t.speed.isNotEmpty()) add(t.speed)
            if (t.eta.isNotEmpty()) add("ETA ${t.eta}")
        }
    }.joinToString(" • ")
    val active = t.status == DlStatus.WAITING || t.status == DlStatus.DOWNLOADING || t.status == DlStatus.PAUSED
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Thumb(t.thumb)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    t.title.ifBlank { t.url },
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall
                )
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
                    Text(
                        t.error, maxLines = 3, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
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
