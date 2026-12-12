package dev.epicwatch

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        GameNotifications.createChannel(this)
        val prefs = getSharedPreferences("epicwatch", MODE_PRIVATE)

        setContent {
            var enabled by remember { mutableStateOf(prefs.getBoolean("enabled", true)) }
            var status by remember { mutableStateOf("Monitoring the Epic Games Store — Slovakia.") }

            val permission = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                status = if (granted) "Notification permission granted."
                    else "Notifications are blocked. Enable them in Android settings."
            }

            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Text("EpicWatch", style = MaterialTheme.typography.headlineLarge)
                        Text("Free-game alerts, with the game's cover art.")
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Background monitoring")
                                Text(if (enabled) "Enabled" else "Paused",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            Switch(checked = enabled, onCheckedChange = { value ->
                                enabled = value
                                prefs.edit().putBoolean("enabled", value).apply()
                                if (value) WorkScheduler.enable(this@MainActivity)
                                else WorkScheduler.disable(this@MainActivity)
                                status = if (value) "Monitoring enabled." else "Monitoring paused."
                            })
                        }
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                if (Build.VERSION.SDK_INT >= 33 &&
                                    ContextCompat.checkSelfPermission(
                                        this@MainActivity, Manifest.permission.POST_NOTIFICATIONS
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                else {
                                    WorkScheduler.checkNow(this@MainActivity)
                                    status = "Check queued. Android will run it shortly."
                                }
                            }
                        ) { Text("Check now") }
                        Text(status, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Checks are scheduled every 15 minutes, but Android may delay background " +
                            "work due to battery and system restrictions. The first check quietly " +
                            "records games already free. Claim opens the official Epic Store page.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
        if (prefs.getBoolean("enabled", true)) WorkScheduler.enable(this)
    }
}
