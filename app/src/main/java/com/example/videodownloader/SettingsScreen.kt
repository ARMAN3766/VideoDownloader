package com.example.videodownloader

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Where "Rate Us" opens. Change this to the page of your app store when you have one for ratings.
private const val RATE_URL = "https://github.com/ARMAN3766/ARMAN-APP-STORE"

@Composable
private fun SRow(emoji: String, title: String, sub: String, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit) {
    val base = Modifier
        .fillMaxWidth()
        .padding(vertical = 5.dp)
        .clip(RoundedCornerShape(20.dp))
        .background(CardBg)
        .border(1.dp, Accent.primary.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
    Row(
        (if (onClick != null) base.clickable(onClick = onClick) else base).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Accent.primary.copy(alpha = 0.25f)),
            contentAlignment = Alignment.Center
        ) { Text(emoji, fontSize = 22.sp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(sub, style = MaterialTheme.typography.bodySmall)
        }
        trailing()
    }
}

@Composable
private fun QChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) Brush.verticalGradient(listOf(Accent.primary, Accent.primary.copy(alpha = 0.6f)))
                else Brush.verticalGradient(listOf(Color(0xFF241A5C), Color(0xFF241A5C)))
            )
            .border(1.dp, Accent.primary.copy(alpha = if (selected) 1f else 0.4f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp)
    ) { Text(if (selected) "✓ $label" else label, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
}

@Composable
private fun SwitchRow(emoji: String, title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    SRow(emoji, title, sub) { Switch(checked = checked, onCheckedChange = onChange) }
}

@Composable
private fun Header(title: String, sub: String, trailing: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(46.dp).clip(CircleShape).background(Accent.primary.copy(alpha = 0.35f))
                .border(1.5.dp, Accent.primary, CircleShape).clickable(onClick = onBack),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(sub, style = MaterialTheme.typography.bodySmall)
        }
        Text(trailing, fontSize = 34.sp)
    }
}

@Composable
fun SettingsTab(prefs: SharedPreferences, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var page by remember { mutableStateOf(0) }
    var resetKey by remember { mutableStateOf(0) }
    var askReset by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var showFolder by remember { mutableStateOf(false) }
    var langMenu by remember { mutableStateOf(false) }
    var engineMsg by remember { mutableStateOf("") }
    var engineBusy by remember { mutableStateOf(false) }

    var defQuality by remember(resetKey) { mutableStateOf(prefs.getInt("default_quality", 720)) }
    var defAudio by remember(resetKey) { mutableStateOf(prefs.getBoolean("default_audio", false)) }
    var bubbleOn by remember(resetKey) { mutableStateOf(prefs.getBoolean("bubble_enabled", true)) }
    var bubbleAll by remember(resetKey) { mutableStateOf(prefs.getBoolean("bubble_all", false)) }
    var notif by remember(resetKey) { mutableStateOf(prefs.getBoolean("notif", true)) }
    var secure by remember(resetKey) { mutableStateOf(prefs.getBoolean("secure", true)) }
    var privDef by remember(resetKey) { mutableStateOf(prefs.getBoolean("priv_default", false)) }
    var folder by remember(resetKey) { mutableStateOf(prefs.getString("folder", "VideoDownloader") ?: "VideoDownloader") }
    var folderEdit by remember { mutableStateOf("") }

    val tick = Auto.tick
    val overlayOk = remember(tick) { Settings.canDrawOverlays(ctx) }
    val a11yOk = remember(tick) {
        (Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "")
            .contains(ctx.packageName + "/")
    }
    val version = remember {
        try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "" } catch (e: Exception) { "" }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .verticalScroll(rememberScrollState())
    ) {
        if (page == 0) {
            Header("Settings", tr("Customize your downloader experience", "আপনার পছন্দমতো সাজান"), "🎬", onBack)

            // Download quality
            Column(
                Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(20.dp)).background(CardBg)
                    .border(1.dp, Accent.primary.copy(alpha = 0.45f), RoundedCornerShape(20.dp)).padding(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Accent.primary.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center
                    ) { Text("💎", fontSize = 22.sp) }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(tr("Download Quality", "ডাউনলোড কোয়ালিটি"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        Text(tr("Saved permanently. Used when you tap Download without searching first.", "স্থায়ীভাবে সেভ থাকে। সার্চ না করে সরাসরি Download চাপলে এটাই লাগবে।"), style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(360, 480, 720, 1080, 0).forEach { q ->
                        QChip(if (q == 0) "Best" else "${q}p", defQuality == q) {
                            defQuality = q
                            prefs.edit().putInt("default_quality", q).apply()
                        }
                    }
                }
            }

            SwitchRow("🎵", "Audio Only (MP3)", tr("Download audio as MP3", "শুধু অডিও MP3 হিসেবে ডাউনলোড"), defAudio) { v ->
                defAudio = v
                prefs.edit().putBoolean("default_audio", v).apply()
            }

            SwitchRow("🎈", "Floating Download Button", tr("Show floating button over other apps", "অন্য অ্যাপের ওপর ভাসমান বাটন দেখান"), bubbleOn) { v ->
                bubbleOn = v
                prefs.edit().putBoolean("bubble_enabled", v).apply()
            }
            if (bubbleOn) {
                Column(
                    Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(16.dp))
                        .background(Accent.primary.copy(alpha = 0.12f)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (overlayOk && a11yOk) {
                        Text(tr("✅ Ready. The button appears while a video is playing. Tap = download, press and hold then drag = move.", "✅ প্রস্তুত। ভিডিও চলার সময় বাটন আসবে। চাপলে ডাউনলোড, চেপে ধরে টেনে সরানো যায়।"), style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text(tr("Two permissions are needed:", "দুটি অনুমতি লাগবে:"), style = MaterialTheme.typography.bodySmall)
                        if (!overlayOk) OutlinedButton(onClick = {
                            ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName)))
                        }, modifier = Modifier.fillMaxWidth()) { Text("❌ 1. Allow display over other apps") }
                        if (!a11yOk) OutlinedButton(onClick = {
                            ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }, modifier = Modifier.fillMaxWidth()) { Text("❌ 2. Turn on Accessibility service") }
                        Text(
                            "Android 13+: Settings › Apps › Video Downloader › ⋮ › Allow restricted settings",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            SRow("🎨", "App Theme", tr("Choose your favorite theme", "পছন্দের থিম বেছে নিন") ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Accent.choices.forEachIndexed { i, c ->
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).background(c)
                                .border(if (Accent.idx == i) 3.dp else 0.dp, Color.White, CircleShape)
                                .clickable {
                                    Accent.idx = i
                                    prefs.edit().putInt("accent", i).apply()
                                }
                        )
                    }
                }
            }

            SRow("📁", "Download Location", "/storage/emulated/0/Download/$folder") {
                OutlinedButton(onClick = { folderEdit = folder; showFolder = true }) { Text("Change") }
            }

            SRow("🌐", "Language", tr("Select app language", "অ্যাপের ভাষা বেছে নিন")) {
                Box {
                    OutlinedButton(onClick = { langMenu = true }) { Text(if (Lang.bn) "বাংলা ▾" else "English ▾") }
                    DropdownMenu(expanded = langMenu, onDismissRequest = { langMenu = false }) {
                        DropdownMenuItem(text = { Text("English") }, onClick = {
                            Lang.bn = false
                            prefs.edit().putString("lang", "en").apply()
                            langMenu = false
                        })
                        DropdownMenuItem(text = { Text("বাংলা") }, onClick = {
                            Lang.bn = true
                            prefs.edit().putString("lang", "bn").apply()
                            langMenu = false
                        })
                    }
                }
            }

            SwitchRow("🔔", "Notifications", tr("Show download notifications", "ডাউনলোড নোটিফিকেশন দেখান"), notif) { v ->
                notif = v
                prefs.edit().putBoolean("notif", v).apply()
            }

            SRow("🔧", tr("Update download engine", "ডাউনলোড ইঞ্জিন আপডেট"),
                if (engineMsg.isNotEmpty()) engineMsg else tr("Fixes sites that stopped downloading. Needs internet.", "যে সাইটের ভিডিও ডাউনলোড হচ্ছে না সেটা ঠিক করে। ইন্টারনেট লাগবে।"),
                onClick = {
                    if (!engineBusy) {
                        engineBusy = true
                        engineMsg = tr("Updating...", "আপডেট হচ্ছে...")
                        appScope.launch {
                            val msg = withContext(Dispatchers.IO) {
                                try {
                                    val st = YoutubeDL.getInstance().updateYoutubeDL(ctx.applicationContext, YoutubeDL.UpdateChannel.NIGHTLY)
                                    "Result: " + (st?.name ?: "DONE")
                                } catch (e: Throwable) {
                                    "Failed: " + (e.message ?: "unknown").take(120)
                                }
                            }
                            engineMsg = msg
                            engineBusy = false
                        }
                    }
                }
            ) {
                if (engineBusy) CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                else Text("›", fontSize = 26.sp)
            }

            SRow("⚙️", "Other Settings", tr("More options and preferences", "আরও অপশন"), onClick = { page = 1 }) { Text("›", fontSize = 26.sp) }

            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { askReset = true },
                    modifier = Modifier.weight(1f).height(56.dp),
                    shape = RoundedCornerShape(28.dp)
                ) { Text("🔄 Reset Settings", fontWeight = FontWeight.Bold) }
                Button(
                    onClick = {
                        try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(RATE_URL))) } catch (_: Exception) {}
                    },
                    modifier = Modifier.weight(1f).height(56.dp),
                    shape = RoundedCornerShape(28.dp)
                ) { Text("⭐ Rate Us", fontWeight = FontWeight.Bold) }
            }

            SRow("ℹ️", "App Info", tr("App version, about and more", "ভার্সন ও আপ সম্পর্কে"), onClick = { showInfo = true }) {
                Text("v$version  ›", fontSize = 14.sp)
            }
        } else {
            Header("Other Settings", tr("More options and preferences", "আরও অপশন"), "⚙️") { page = 0 }

            SwitchRow("🛡️", tr("Hide app screen", "স্ক্রিন লুকান"), tr("Block screenshots and Recent apps preview", "স্ক্রিনশট ও Recent apps প্রিভিউ বন্ধ"), secure) { v ->
                secure = v
                prefs.edit().putBoolean("secure", v).apply()
                (ctx as? Activity)?.let { applySecure(it, v) }
            }
            SwitchRow("🔒", tr("Private folder by default", "ডিফল্টভাবে Private folder"), tr("Files are kept out of the gallery", "ফাইল গ্যালারিতে দেখাবে না"), privDef) { v ->
                privDef = v
                prefs.edit().putBoolean("priv_default", v).apply()
            }
            SwitchRow("📲", tr("Show button in all apps", "সব অ্যাপে বাটন দেখাও"), tr("Not only while a video is playing", "শুধু ভিডিও চলার সময় নয়, সবসময়"), bubbleAll) { v ->
                bubbleAll = v
                prefs.edit().putBoolean("bubble_all", v).apply()
            }
            SRow("🔍", tr("Copy last screen info", "শেষ স্ক্রিনের তথ্য কপি"), tr("For fixing the floating button", "ভাসমান বাটন ঠিক করার জন্য"), onClick = {
                val d = prefs.getString("last_dump", "") ?: ""
                if (d.isBlank()) {
                    Toast.makeText(ctx, "এখনো কোনো স্ক্রিন তথ্য নেই", Toast.LENGTH_LONG).show()
                } else {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("screen", d))
                    Toast.makeText(ctx, "কপি হয়েছে (${d.length} অক্ষর)", Toast.LENGTH_LONG).show()
                }
            }) { Text("›", fontSize = 26.sp) }
            Text(
                tr(
                    "Tip: in any app, tap Share on a video and choose Video Downloader. That video goes straight into the queue.",
                    "টিপ: যেকোনো অ্যাপে ভিডিওর Share চেপে Video Downloader বেছে নিন। ওই ভিডিও সরাসরি কিউতে যাবে।"
                ),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(8.dp)
            )
        }
    }

    if (askReset) {
        AlertDialog(
            onDismissRequest = { askReset = false },
            title = { Text("Reset Settings?") },
            text = { Text(tr("All settings go back to their defaults. Your downloads are not touched.", "সব সেটিং আগের অবস্থায় ফিরবে। আপনার ডাউনলোড অক্ষত থাকবে।")) },
            confirmButton = {
                TextButton(onClick = {
                    prefs.edit()
                        .remove("default_quality").remove("default_audio").remove("bubble_enabled").remove("bubble_all")
                        .remove("accent").remove("lang").remove("notif").remove("folder").remove("secure")
                        .remove("priv_default").remove("bubble_x").remove("bubble_y")
                        .apply()
                    Accent.idx = 0
                    Lang.bn = false
                    (ctx as? Activity)?.let { applySecure(it, true) }
                    resetKey++
                    askReset = false
                    Toast.makeText(ctx, "Settings reset", Toast.LENGTH_SHORT).show()
                }) { Text("Reset", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { askReset = false }) { Text(tr("Cancel", "বাতিল")) } }
        )
    }

    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text("Video Downloader") },
            text = {
                Text(
                    "Version $version\n\n" + tr(
                        "Free for everyone. No ads. No subscription.\nDownload only what you have the right to save.",
                        "সবার জন্য বিনামূল্যে। কোনো বিজ্ঞাপন নেই। কোনো সাবস্ক্রিপশন নেই।\nযেটি সংরক্ষণের অধিকার আপনার আছে শুধু সেটিই ডাউনলোড করুন।"
                    )
                )
            },
            confirmButton = { TextButton(onClick = { showInfo = false }) { Text("OK") } }
        )
    }

    if (showFolder) {
        AlertDialog(
            onDismissRequest = { showFolder = false },
            title = { Text(tr("Download folder name", "ডাউনলোড ফোল্ডারের নাম")) },
            text = {
                Column {
                    Text("/storage/emulated/0/Download/", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = folderEdit,
                        onValueChange = { v -> folderEdit = v.filter { c -> c.isLetterOrDigit() || c == '_' || c == '-' || c == ' ' } },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val f = folderEdit.trim().ifBlank { "VideoDownloader" }
                    folder = f
                    prefs.edit().putString("folder", f).apply()
                    showFolder = false
                }) { Text(tr("Save", "সেভ")) }
            },
            dismissButton = { TextButton(onClick = { showFolder = false }) { Text(tr("Cancel", "বাতিল")) } }
        )
    }
}
