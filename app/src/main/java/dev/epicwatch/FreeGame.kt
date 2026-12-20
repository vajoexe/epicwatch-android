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

/** A complete Epic library snapshot used for ownership filtering. */
data class OwnedLibrary(
    val catalogItemIds: Set<String>,
    val titles: Set<String>
)
