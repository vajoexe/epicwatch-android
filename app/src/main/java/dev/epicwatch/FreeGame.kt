package dev.epicwatch

data class FreeGame(
    /** Storefront offer ID, used as the stable notification/baseline key. */
    val id: String,
    val title: String,
    val slug: String,
    val imageUrl: String?,
    val endDate: String?,
    /** Actual catalog products represented by this offer (not the offer ID). */
    val catalogItemIds: Set<String> = setOf(id)
) {
    val storeUrl: String get() = "https://store.epicgames.com/p/$slug"
}
