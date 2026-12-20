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
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val EpicBackground = Color(0xFF0D0E14)
private val EpicSurface = Color(0xFF191B26)
private val EpicPurple = Color(0xFF9B8CFF)
private val EpicMint = Color(0xFF8DE6C5)

@androidx.compose.runtime.Composable
private fun EpicWatchMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.clip(RoundedCornerShape(14.dp))) {
        val scale = size.width / 512f
        val corner = androidx.compose.ui.geometry.CornerRadius(64f * scale)
        drawRoundRect(color = Color(0xFF08070D), cornerRadius = corner)
        val gradient = Brush.linearGradient(
            colors = listOf(Color(0xFFFF9BEF), Color(0xFFD45AF0), Color(0xFF7950D8), Color(0xFF44308E)),
            start = androidx.compose.ui.geometry.Offset(size.width * 0.12f, size.height * 0.08f),
            end = androidx.compose.ui.geometry.Offset(size.width * 0.88f, size.height * 0.92f)
        )
        val top = Path().apply { moveTo(58f * scale, 256f * scale); cubicTo(111f * scale, 196f * scale, 180f * scale, 166f * scale, 256f * scale, 166f * scale); cubicTo(332f * scale, 166f * scale, 401f * scale, 196f * scale, 454f * scale, 256f * scale) }
        val bottom = Path().apply { moveTo(58f * scale, 256f * scale); cubicTo(111f * scale, 316f * scale, 180f * scale, 346f * scale, 256f * scale, 346f * scale); cubicTo(332f * scale, 346f * scale, 401f * scale, 316f * scale, 454f * scale, 256f * scale) }
        val lineStyle = Stroke(22f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawPath(top, brush = gradient, style = lineStyle)
        drawPath(bottom, brush = gradient, style = lineStyle)
        drawCircle(
            brush = gradient,
            radius = 90f * scale,
            center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f),
            style = Stroke(20f * scale)
        )
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Draw the app background edge-to-edge, behind both system bars.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 29) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        GameNotifications.createChannel(this)
        val prefs = getSharedPreferences("epicwatch", MODE_PRIVATE)

        setContent {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            var enabled by remember { mutableStateOf(prefs.getBoolean("enabled", true)) }
            var status by remember { mutableStateOf("Background checks are scheduled automatically") }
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
                            // Epic sign-in is optional: without it, show every active offer.
                            // When signed in, add library ownership filtering as a bonus.
                            val token = EpicAuthManager.getValidAccessToken(context)
                            val visibleGames = if (token != null) {
                                EpicStoreApi.filterOwnedGames(
                                    promotions,
                                    EpicStoreApi.getOwnedCatalogItemIds(token),
                                    EpicStoreApi.getOwnedCatalogTitles(token)
                                )
                            } else {
                                promotions
                            }
                            val alreadyChecked = prefs.getStringSet("seen_ids", emptySet())
                                ?.toSet().orEmpty()
                            visibleGames.filterNot { it.id in alreadyChecked }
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
                    // Only the scrollable content observes safe insets. The Surface
                    // itself remains edge-to-edge, so its background fills system-bar areas.
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            start = 20.dp, top = 28.dp, end = 20.dp, bottom = 32.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                EpicWatchMark(Modifier.size(44.dp))
                                Spacer(Modifier.width(12.dp))
                                Text("EPICWATCH", fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp)
                                Spacer(Modifier.weight(1f))
                                Box(
                                    Modifier.size(9.dp).clip(CircleShape)
                                        .background(if (enabled) EpicMint else Color.Gray)
                                )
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
                                            ?: "Browse every offer. Sign in to hide games already in your library.",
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
                                                status = "Signed out · ownership filtering disabled"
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
                                            Text(
                                                "Checks run every 15 minutes at minimum; Android may delay them to save battery.",
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                style = MaterialTheme.typography.labelSmall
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
                                        Text("No new giveaways to show",
                                            fontWeight = FontWeight.SemiBold)
                                        Text(
                                            if (accountName != null)
                                                "Current offers are either already owned or have already been handled by the notification check."
                                            else
                                                "Current offers have already been handled by notifications, or there are no active giveaways. Sign in to filter out games already in your library.",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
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
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Text(
                                                    game.title,
                                                    modifier = Modifier.weight(1f),
                                                    fontSize = 16.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Button(
                                                    onClick = {
                                                        val intent = Intent(
                                                            Intent.ACTION_VIEW,
                                                            Uri.parse(game.storeUrl)
                                                        )
                                                        context.startActivity(intent)
                                                    },
                                                    modifier = Modifier.height(36.dp),
                                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                                        horizontal = 12.dp,
                                                        vertical = 0.dp
                                                    ),
                                                    shape = RoundedCornerShape(10.dp)
                                                ) {
                                                    Text("View on Epic", fontSize = 12.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }


                    }
                }
            }
        }

        if (prefs.getBoolean("enabled", true)) WorkScheduler.enable(this)
    }
}
