package com.example.videodownloader

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun SettingsTab(prefs: SharedPreferences) {
    val ctx = LocalContext.current
    var secure by remember { mutableStateOf(prefs.getBoolean("secure", true)) }
    var privDef by remember { mutableStateOf(prefs.getBoolean("priv_default", false)) }
    var folder by remember { mutableStateOf(prefs.getString("folder", "VideoDownloader") ?: "VideoDownloader") }
    var defQuality by remember { mutableStateOf(prefs.getInt("default_quality", 720)) }
    var defAudio by remember { mutableStateOf(prefs.getBoolean("default_audio", false)) }
    var bubbleAll by remember { mutableStateOf(prefs.getBoolean("bubble_all", false)) }
    val tick = Auto.tick
    val overlayOk = remember(tick) { Settings.canDrawOverlays(ctx) }
    val a11yOk = remember(tick) {
        (Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "")
            .contains(ctx.packageName + "/")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Default download quality", style = MaterialTheme.typography.titleMedium)
                Text(
                    "এখানে একবার বাছাই করলে স্থায়ীভাবে থাকবে। লিংক Paste করে সরাসরি Download চাপলে এই কোয়ালিটিতেই ডাউনলোড হবে।",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(360, 480, 720, 1080, 0).forEach { q ->
                        FilterChip(
                            selected = defQuality == q,
                            onClick = {
                                defQuality = q
                                prefs.edit().putInt("default_quality", q).apply()
                            },
                            label = { Text(if (q == 0) "Best" else "${q}p") }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Audio only (MP3) by default", modifier = Modifier.weight(1f))
                    Switch(checked = defAudio, onCheckedChange = { v ->
                        defAudio = v
                        prefs.edit().putBoolean("default_audio", v).apply()
                    })
                }
            }
        }

        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Floating download button", style = MaterialTheme.typography.titleMedium)
                Text(
                    "গোল বেগুনি বাটনটি ভিডিও দেখার অ্যাপে (YouTube, Facebook, Instagram, TikTok, X, Pinterest, ব্রাউজার) স্ক্রিনের ডান পাশে দেখাবে। ভিডিওর Share → Copy link করে বাটনে চাপলে অ্যাপ না খুলেই ডাউনলোড কিউতে যোগ হবে (ছবির লিংক হলে ছবি ডাউনলোড হবে)। দুটি অনুমতি লাগবে, নিচের স্ট্যাটাস দেখে নিন।",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    (if (overlayOk) "✅ " else "❌ ") + "Display over other apps: " + (if (overlayOk) "ON" else "OFF"),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    (if (a11yOk) "✅ " else "❌ ") + "Accessibility service: " + (if (a11yOk) "ON" else "OFF"),
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedButton(onClick = {
                    ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName)))
                }, modifier = Modifier.fillMaxWidth()) { Text("1. Allow display over other apps") }
                OutlinedButton(onClick = {
                    ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }, modifier = Modifier.fillMaxWidth()) { Text("2. Turn on Accessibility service") }
                Text(
                    "Accessibility তালিকায় সামনে Video Downloader খুঁজে চালু করুন (হয়তো Installed apps বা Downloaded apps এর ভেতরে)। Android 13+ এ সাইডলোড করা অ্যাপে এটা বন্ধ থাকলে: ফোনের Settings › Apps › Video Downloader › তিন ডট › Allow restricted settings। চালু হলে \"Floating download button চালু হয়েছে\" বার্তা আসবে।",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("সব অ্যাপে বাটন দেখাও", modifier = Modifier.weight(1f))
                    Switch(checked = bubbleAll, onCheckedChange = { v ->
                        bubbleAll = v
                        prefs.edit().putBoolean("bubble_all", v).apply()
                    })
                }
            }
        }

        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Privacy & storage", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("স্ক্রিনশট ব্লক ও Recent apps এ লুকানো", modifier = Modifier.weight(1f))
                    Switch(checked = secure, onCheckedChange = { v ->
                        secure = v
                        prefs.edit().putBoolean("secure", v).apply()
                        (ctx as? Activity)?.let { applySecure(it, v) }
                    })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("ডিফল্টভাবে Private folder", modifier = Modifier.weight(1f))
                    Switch(checked = privDef, onCheckedChange = { v ->
                        privDef = v
                        prefs.edit().putBoolean("priv_default", v).apply()
                    })
                }
                OutlinedTextField(
                    value = folder,
                    onValueChange = { v ->
                        val f = v.filter { c -> c.isLetterOrDigit() || c == '_' || c == '-' || c == ' ' }
                        folder = f
                        prefs.edit().putString("folder", f).apply()
                    },
                    label = { Text("Downloads ফোল্ডারের নাম") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "গোপনীয়তা: অ্যাপ কোনো অ্যানালিটিক্সে লিংক বা ডেটা পাঠায় না। Private folder এর ফাইল গ্যালারিতে দেখায় না।",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
