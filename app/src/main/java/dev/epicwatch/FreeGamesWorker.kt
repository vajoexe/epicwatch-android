package dev.epicwatch

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FreeGamesWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val games = EpicStoreApi.getActiveFreeGames()
            val prefs = applicationContext.getSharedPreferences("epicwatch", Context.MODE_PRIVATE)
            val seen = prefs.getStringSet("seen_ids", emptySet())?.toMutableSet() ?: mutableSetOf()

            // First successful poll establishes a quiet baseline.
            if (!prefs.getBoolean("baseline_done", false)) {
                seen.addAll(games.map { it.id })
                prefs.edit().putStringSet("seen_ids", seen)
                    .putBoolean("baseline_done", true).apply()
                return@withContext Result.success()
            }

            games.filter { it.id !in seen }.forEach { GameNotifications.show(applicationContext, it) }
            seen.addAll(games.map { it.id })
            prefs.edit().putStringSet("seen_ids", seen.toList().takeLast(300).toSet()).apply()
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
