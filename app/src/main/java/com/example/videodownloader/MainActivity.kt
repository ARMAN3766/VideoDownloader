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

// কোনো লিংক বাইরে থেকে এলে এখানে জমা হয়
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
    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 },
                    icon = { Icon(Icons.Default.Home, contentDescription = null) },
                    label = { Text("Home") }
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 },
                    icon = {
                        BadgedBox(badge = { if (active > 0) Badge { Text("$active") } }) {
                            Icon(Icons.Default.Download, contentDescription = null)
                        }
                    },
                    label = { Text("Downloads") }
                )
                NavigationBarItem(
                    selected = tab == 2, onClick = { tab = 2 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text("Settings") }
                )
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> HomeTab(prefs) { tab = 1 }
                1 -> DownloadsTab(prefs)
                else -> SettingsTab(prefs)
            }
        }
    }
}
