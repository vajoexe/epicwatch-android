package dev.epicwatch

data class FreeGame(
    val id: String,
    val title: String,
    val slug: String,
    val imageUrl: String?,
    val endDate: String?
) {
    val storeUrl: String get() = "https://store.epicgames.com/p/$slug"
}
