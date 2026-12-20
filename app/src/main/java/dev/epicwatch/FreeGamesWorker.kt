package dev.epicwatch

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FreeGamesWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val promotions = EpicStoreApi.getActiveFreeGames()

            // Account login is optional. Without a token, notify for every active offer.
            // With a token, ownership filtering prevents notifications for games in the library.
            val accessToken = EpicAuthManager.getValidAccessToken(applicationContext)
            val games = if (accessToken != null) {
                val ownedIds = EpicStoreApi.getOwnedCatalogItemIds(accessToken)
                val ownedTitles = EpicStoreApi.getOwnedCatalogTitles(accessToken)
                EpicStoreApi.filterOwnedGames(promotions, ownedIds, ownedTitles)
            } else {
                promotions
            }

            val prefs = applicationContext.getSharedPreferences("epicwatch", Context.MODE_PRIVATE)
            val seen = prefs.getStringSet("seen_ids", emptySet())?.toMutableSet() ?: mutableSetOf()
            if (!prefs.getBoolean("baseline_done", false)) {
                seen.addAll(games.map { it.id })
                prefs.edit().putStringSet("seen_ids", seen)
                    .putBoolean("baseline_done", true).apply()
                return@withContext Result.success()
            }

            games.filter { it.id !in seen }
                .forEach { GameNotifications.show(applicationContext, it) }
            seen.addAll(games.map { it.id })
            prefs.edit().putStringSet("seen_ids", seen.toList().takeLast(300).toSet()).apply()
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
