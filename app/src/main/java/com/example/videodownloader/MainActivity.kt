package com.example.videodownloader

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

// A link that comes from outside the app is put here
object Auto {
    var url by mutableStateOf<String?>(null)
    // bumped every time the app comes to the front, so permission status lines refresh
    var tick by mutableStateOf(0)
}

class MainActivity : ComponentActivity() {
    private val notifPerm =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("vd", Context.MODE_PRIVATE)
        applySecure(this, prefs.getBoolean("secure", true))
        Accent.idx = prefs.getInt("accent", 0)
        Lang.bn = prefs.getString("lang", "en") == "bn"
        // loads history + saved queue and resumes any unfinished downloads
        DownloadManager.init(applicationContext)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        handleAutoUrl(intent)
        setContent {
            AppTheme {
                var intro by remember { mutableStateOf(!prefs.getBoolean("intro_done", false)) }
                if (intro) {
                    IntroScreen {
                        prefs.edit().putBoolean("intro_done", true).apply()
                        intro = false
                    }
                } else {
                    MainScreen(prefs)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Auto.tick++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleAutoUrl(intent)
    }

    private fun handleAutoUrl(i: Intent?) {
        i?.getStringExtra("auto_url")?.let { Auto.url = it }
    }
}

@Composable
fun MainScreen(prefs: SharedPreferences) {
    var tab by remember { mutableStateOf(0) }
    val active = DownloadManager.activeCount()
    val keep = Color(0xFFB8A9FF)
    val navColors = NavigationBarItemDefaults.colors(
        indicatorColor = Accent.primary.copy(alpha = 0.4f),
        selectedIconColor = Color.White,
        selectedTextColor = Color.White,
        unselectedIconColor = keep,
        unselectedTextColor = keep
    )
    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF140D3A)) {
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 }, colors = navColors,
                    icon = { Icon(Icons.Default.Home, contentDescription = null) },
                    label = { Text(tr("Home", "হোম")) }
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 }, colors = navColors,
                    icon = {
                        BadgedBox(badge = { if (active > 0) Badge { Text("$active") } }) {
                            Icon(Icons.Default.Download, contentDescription = null)
                        }
                    },
                    label = { Text(tr("Downloads", "ডাউনলোড")) }
                )
                NavigationBarItem(
                    selected = tab == 2, onClick = { tab = 2 }, colors = navColors,
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text(tr("Settings", "সেটিং")) }
                )
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> HomeTab(prefs, onViewAll = { tab = 1 }, onSettings = { tab = 2 })
                1 -> DownloadsTab(prefs, onSettings = { tab = 2 })
                else -> SettingsTab(prefs, onBack = { tab = 0 })
            }
        }
    }
}
