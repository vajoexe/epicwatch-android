package dev.epicwatch

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val EpicBackground = Color(0xFF0D0E14)
private val EpicSurface = Color(0xFF191B26)
private val EpicPurple = Color(0xFF9B8CFF)
private val EpicMint = Color(0xFF8DE6C5)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        GameNotifications.createChannel(this)
        val prefs = getSharedPreferences("epicwatch", MODE_PRIVATE)

        setContent {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            var enabled by remember { mutableStateOf(prefs.getBoolean("enabled", true)) }
            var status by remember { mutableStateOf("Monitoring Epic giveaways worldwide") }
            var games by remember { mutableStateOf<List<FreeGame>>(emptyList()) }
            var loading by remember { mutableStateOf(true) }
            var feedError by remember { mutableStateOf<String?>(null) }
            var accountName by remember { mutableStateOf(EpicAuthManager.getAccountName(this@MainActivity)) }

            fun refreshGames() {
                scope.launch {
                    loading = true
                    feedError = null
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            val promotions = EpicStoreApi.getActiveFreeGames()
                            val token = EpicAuthManager.getValidAccessToken(context)
                            if (token == null) promotions
                            else EpicStoreApi.filterOwnedGames(
                                promotions,
                                EpicStoreApi.getOwnedCatalogItemIds(token),
                                EpicStoreApi.getOwnedCatalogTitles(token)
                            )
                        }
                    }
                    result.onSuccess { games = it }
                        .onFailure { feedError = it.message ?: "Could not load Epic's promotions feed." }
                    loading = false
                }
            }

            val notificationPermission = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    status = "Notifications enabled · checking for giveaways"
                    WorkScheduler.checkNow(this@MainActivity)
                } else {
                    status = "Notifications are disabled in Android settings"
                }
            }

            val epicLogin = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode == RESULT_OK) {
                    accountName = result.data?.getStringExtra("account_name")
                        ?: EpicAuthManager.getAccountName(this@MainActivity)
                    prefs.edit().remove("baseline_done").remove("seen_ids").apply()
                    status = "Epic account connected · syncing your library"
                    WorkScheduler.checkNow(this@MainActivity)
                    refreshGames()
                }
            }

            LaunchedEffect(Unit) { refreshGames() }

            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = EpicPurple,
                    onPrimary = Color(0xFF171329),
                    secondary = EpicMint,
                    background = EpicBackground,
                    surface = EpicSurface,
                    onSurface = Color(0xFFF2F0FA),
                    onSurfaceVariant = Color(0xFFB7B4C7)
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = EpicBackground
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            start = 20.dp, top = 28.dp, end = 20.dp, bottom = 32.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(0xFFB6A9FF), Color(0xFF7162D9))
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("E", color = Color(0xFF171329), fontSize = 25.sp,
                                        fontWeight = FontWeight.Black)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text("EPICWATCH", fontSize = 22.sp,
                                        fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp)
                                    Text("GIVEAWAY RADAR", fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        letterSpacing = 2.sp)
                                }
                                Spacer(Modifier.weight(1f))
                                Box(
                                    Modifier.size(9.dp).clip(CircleShape)
                                        .background(if (enabled) EpicMint else Color.Gray)
                                )
                            }
                        }

                        item {
                            Card(
                                shape = RoundedCornerShape(26.dp),
                                colors = CardDefaults.cardColors(containerColor = EpicSurface)
                            ) {
                                Box(
                                    Modifier.fillMaxWidth()
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(0xFF292542), Color(0xFF191B26))
                                            )
                                        )
                                        .padding(22.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Text("YOUR NEXT\nFREE GAME.", fontSize = 30.sp,
                                            lineHeight = 34.sp, fontWeight = FontWeight.Black)
                                        Text(
                                            "We'll keep an eye on Epic's weekly giveaways and let you know when something new drops.",
                                            color = Color(0xFFC9C5D8),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                Modifier.clip(CircleShape)
                                                    .background(Color(0xFF34304F))
                                                    .padding(horizontal = 11.dp, vertical = 6.dp)
                                            ) {
                                                Text("SLOVAKIA · SK", color = EpicPurple,
                                                    fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                                    letterSpacing = 1.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Card(
                                shape = RoundedCornerShape(22.dp),
                                colors = CardDefaults.cardColors(containerColor = EpicSurface)
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text("EPIC ACCOUNT", color = EpicMint,
                                        fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.5.sp)
                                    Text(
                                        accountName?.let { "Signed in as $it" }
                                            ?: "Sign in to check which giveaways you already own.",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Button(
                                        onClick = {
                                            if (accountName == null) {
                                                epicLogin.launch(Intent(this@MainActivity, EpicLoginActivity::class.java))
                                            } else {
                                                EpicAuthManager.signOut(this@MainActivity)
                                                accountName = null
                                                prefs.edit().remove("baseline_done").remove("seen_ids").apply()
                                                status = "Signed out · sign in to enable ownership filtering"
                                                refreshGames()
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (accountName == null) EpicPurple else Color(0xFF34313F),
                                            contentColor = if (accountName == null) Color(0xFF171329) else Color.White
                                        )
                                    ) {
                                        Text(
                                            if (accountName == null) "SIGN IN WITH EPIC" else "DISCONNECT EPIC ACCOUNT",
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.8.sp
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            Card(
                                shape = RoundedCornerShape(22.dp),
                                colors = CardDefaults.cardColors(containerColor = EpicSurface)
                            ) {
                                Column(Modifier.fillMaxWidth().padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text("Background monitoring",
                                                fontWeight = FontWeight.SemiBold)
                                            Text(
                                                if (enabled) "Active · checks run automatically"
                                                else "Paused · no background checks",
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        Switch(checked = enabled, onCheckedChange = { value ->
                                            enabled = value
                                            prefs.edit().putBoolean("enabled", value).apply()
                                            if (value) WorkScheduler.enable(this@MainActivity)
                                            else WorkScheduler.disable(this@MainActivity)
                                            status = if (value) "Background monitoring enabled"
                                                else "Background monitoring paused"
                                        })
                                    }
                                    Box(Modifier.fillMaxWidth().height(1.dp)
                                        .background(Color(0xFF30313D)))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(8.dp).clip(CircleShape)
                                            .background(EpicMint))
                                        Spacer(Modifier.width(8.dp))
                                        Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.bodySmall)
                                    }
                                    Button(
                                        onClick = {
                                            if (Build.VERSION.SDK_INT >= 33 &&
                                                ContextCompat.checkSelfPermission(
                                                    this@MainActivity,
                                                    Manifest.permission.POST_NOTIFICATIONS
                                                ) != PackageManager.PERMISSION_GRANTED
                                            ) {
                                                notificationPermission.launch(
                                                    Manifest.permission.POST_NOTIFICATIONS
                                                )
                                            } else {
                                                WorkScheduler.checkNow(this@MainActivity)
                                                status = "A background check has been queued"
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = EpicPurple,
                                            contentColor = Color(0xFF171329)
                                        )
                                    ) {
                                        Text("CHECK FOR GIVEAWAYS", fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.sp)
                                    }
                                }
                            }
                        }

                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("LIVE FROM EPIC", fontSize = 12.sp,
                                        color = EpicMint, fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.6.sp)
                                    Text("Free right now", fontSize = 23.sp,
                                        fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = { refreshGames() },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF292B39),
                                        contentColor = Color.White
                                    )
                                ) { Text("Refresh") }
                            }
                        }

                        if (loading) {
                            item {
                                Box(Modifier.fillMaxWidth().padding(28.dp),
                                    contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = EpicPurple)
                                }
                            }
                        } else if (feedError != null) {
                            item {
                                Card(colors = CardDefaults.cardColors(containerColor = EpicSurface)) {
                                    Column(Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Couldn't reach Epic", fontWeight = FontWeight.Bold)
                                        Text(feedError!!, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Button(onClick = { refreshGames() }) { Text("Try again") }
                                    }
                                }
                            }
                        } else if (games.isEmpty()) {
                            item {
                                Card(colors = CardDefaults.cardColors(containerColor = EpicSurface)) {
                                    Column(Modifier.fillMaxWidth().padding(20.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(if (accountName != null) "You own all current giveaways" else "Nothing free at this moment",
                                            fontWeight = FontWeight.SemiBold)
                                        Text(if (accountName != null) "No new games to notify you about right now." else "Sign in to filter out games already in your library.",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        } else {
                            items(games, key = { it.id }) { game ->
                                Card(
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(containerColor = EpicSurface)
                                ) {
                                    Column {
                                        if (game.imageUrl != null) {
                                            AsyncImage(
                                                model = game.imageUrl,
                                                contentDescription = "${game.title} cover art",
                                                modifier = Modifier.fillMaxWidth()
                                                    .aspectRatio(16f / 9f)
                                                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)),
                                                contentScale = ContentScale.Crop
                                            )
                                        }
                                        Column(Modifier.fillMaxWidth().padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Text(game.title, fontSize = 18.sp,
                                                fontWeight = FontWeight.Bold)
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text("FREE NOW", color = EpicMint,
                                                    fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                                    letterSpacing = 1.sp)
                                                Spacer(Modifier.weight(1f))
                                                Button(
                                                    onClick = {
                                                        val intent = Intent(
                                                            Intent.ACTION_VIEW,
                                                            Uri.parse(game.storeUrl)
                                                        )
                                                        context.startActivity(intent)
                                                    },
                                                    shape = RoundedCornerShape(12.dp)
                                                ) { Text("View on Epic") }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Text(
                                "Checks are scheduled every 15 minutes at minimum; Android may delay them to save battery. Sign in to exclude owned games. Claiming is completed on Epic's official store page.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }

        if (prefs.getBoolean("enabled", true)) WorkScheduler.enable(this)
    }
}
