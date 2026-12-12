package dev.epicwatch

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import okhttp3.OkHttpClient
import okhttp3.Request

object GameNotifications {
    private const val CHANNEL = "epicwatch_free_games"
    private val http = OkHttpClient()

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL, "Epic free games", NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "New free-game giveaway notifications" }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    fun show(context: Context, game: FreeGame) {
        createChannel(context)
        val open = Intent(Intent.ACTION_VIEW, Uri.parse(game.storeUrl))
        val contentIntent = PendingIntent.getActivity(
            context, game.id.hashCode(), open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Free on Epic: ${game.title}")
            .setContentText("A new giveaway is available. Tap to open the store page.")
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .addAction(android.R.drawable.ic_menu_view, "Claim", contentIntent)

        val bitmap = game.imageUrl?.let(::downloadCover)
        if (bitmap != null) {
            builder.setLargeIcon(bitmap)
                .setStyle(NotificationCompat.BigPictureStyle().bigPicture(bitmap)
                    .bigLargeIcon(null as android.graphics.Bitmap?)
                    .setSummaryText("Available free on the Epic Games Store"))
        }
        try {
            NotificationManagerCompat.from(context).notify(game.id.hashCode(), builder.build())
        } catch (_: SecurityException) {
            // Android 13+: user has not granted notification permission.
        }
    }

    private fun downloadCover(url: String): android.graphics.Bitmap? = runCatching {
        val request = Request.Builder().url(url).build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            response.body?.byteStream()?.use { BitmapFactory.decodeStream(it) }
        }
    }.getOrNull()
}
