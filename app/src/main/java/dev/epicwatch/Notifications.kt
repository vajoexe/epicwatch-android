package dev.epicwatch

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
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
                CHANNEL,
                "Epic free games",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "New free-game giveaway notifications"
            }
            context.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }

    fun show(context: Context, game: FreeGame) {
        createChannel(context)
        val storeIntent = Intent(Intent.ACTION_VIEW, Uri.parse(game.storeUrl))
        val contentIntent = PendingIntent.getActivity(
            context,
            game.id.hashCode(),
            storeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Free on Epic: ${game.title}")
            .setContentText("Your next free game is waiting.")
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .addAction(
                android.R.drawable.ic_menu_view,
                "Claim on Epic",
                contentIntent
            )

        val cover = game.imageUrl?.let(::downloadCover)
        if (cover != null) {
            builder
                .setLargeIcon(cover)
                .setStyle(
                    NotificationCompat.BigPictureStyle()
                        .bigPicture(cover)
                        .bigLargeIcon(null as Bitmap?)
                        .setSummaryText("Open the Epic Store to claim this giveaway.")
                )
        }

        try {
            NotificationManagerCompat.from(context)
                .notify(game.id.hashCode(), builder.build())
        } catch (_: SecurityException) {
            // Android 13+: notifications are unavailable until permission is granted.
        }
    }

    private fun downloadCover(url: String): Bitmap? = runCatching {
        if (!url.startsWith("https://")) return null
        val request = Request.Builder().url(url).build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            response.body?.byteStream()?.use { stream -> BitmapFactory.decodeStream(stream) }
        }
    }.getOrNull()
}
