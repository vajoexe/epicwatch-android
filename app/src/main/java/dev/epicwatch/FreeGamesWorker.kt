package dev.epicwatch

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FreeGamesWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            // Without an account we cannot know which offers are already owned.
            val accessToken = EpicAuthManager.getValidAccessToken(applicationContext)
                ?: return@withContext Result.success()
            val promotions = EpicStoreApi.getActiveFreeGames()
            // Never interpret an unavailable or partial library as an empty library.
            val ownedIds = EpicStoreApi.getOwnedCatalogItemIds(accessToken)
            val ownedTitles = EpicStoreApi.getOwnedCatalogTitles(accessToken)
            val games = EpicStoreApi.filterOwnedGames(promotions, ownedIds, ownedTitles)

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
