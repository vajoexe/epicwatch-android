package dev.epicwatch

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.time.Instant

/** Epic storefront promotions and authenticated library API client. */
object EpicStoreApi {
    private val client = OkHttpClient()
    private const val FEED =
        "https://store-site-backend-static-ipv4.ak.epicgames.com/freeGamesPromotions" +
        "?locale=en-US"
    private const val LIBRARY =
        "https://library-service.live.use1a.on.epicgames.com/library/api/public/items"

    fun getActiveFreeGames(): List<FreeGame> {
        val request = Request.Builder().url(FEED)
            .header("User-Agent", "EpicWatch-Android/0.4").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Epic storefront returned HTTP ${response.code}")
            val body = response.body?.string() ?: error("Epic returned an empty response")
            return parseActiveFreeGames(body, Instant.now())
        }
    }

    /** Fetches every library page. Any failed page fails the whole sync; partial libraries are unsafe. */
    fun getOwnedCatalogItemIds(accessToken: String): Set<String> {
        require(accessToken.isNotBlank()) { "Epic account is not authenticated." }
        val owned = linkedSetOf<String>()
        val visitedCursors = mutableSetOf<String>()
        var cursor: String? = null
        do {
            val url = LIBRARY.toHttpUrl().newBuilder()
                .addQueryParameter("includeMetadata", "true")
                .apply { cursor?.let { addQueryParameter("cursor", it) } }
                .build()
            val request = Request.Builder().url(url)
                .header("Authorization", "Bearer $accessToken")
                .header("User-Agent", "UELauncher/14.0.8-22004686")
                .header("Accept", "application/json").get().build()
            val payload = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("Epic library request failed (HTTP ${response.code}).")
                response.body?.string() ?: error("Epic returned an empty library response.")
            }
            val json = JSONObject(payload)
            owned.addAll(parseOwnedCatalogItemIds(payload))
            val next = json.optJSONObject("responseMetadata")?.optString("nextCursor")
                ?.takeIf { it.isNotBlank() && it != "null" }
            if (next != null && !visitedCursors.add(next)) {
                error("Epic library pagination returned a repeated cursor.")
            }
            cursor = next
        } while (cursor != null)
        return owned
    }

    fun getOwnedCatalogTitles(accessToken: String): Set<String> {
        require(accessToken.isNotBlank()) { "Epic account is not authenticated." }
        val titles = linkedSetOf<String>()
        val visited = mutableSetOf<String>()
        var cursor: String? = null
        do {
            val url = LIBRARY.toHttpUrl().newBuilder()
                .addQueryParameter("includeMetadata", "true")
                .apply { cursor?.let { addQueryParameter("cursor", it) } }.build()
            val request = Request.Builder().url(url)
                .header("Authorization", "Bearer $accessToken")
                .header("User-Agent", "UELauncher/14.0.8-22004686")
                .header("Accept", "application/json").get().build()
            val payload = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("Epic library request failed (HTTP ${response.code}).")
                response.body?.string() ?: error("Epic returned an empty library response.")
            }
            val json = JSONObject(payload)
            if (!json.has("records")) error("Epic returned an incomplete library page.")
            titles.addAll(parseOwnedCatalogTitles(payload))
            val next = json.optJSONObject("responseMetadata")?.optString("nextCursor")
                ?.takeIf { it.isNotBlank() && it != "null" }
            if (next != null && !visited.add(next)) error("Epic library pagination returned a repeated cursor.")
            cursor = next
        } while (cursor != null)
        return titles
    }

    /**
     * The storefront element's top-level id is an offer id, not necessarily a
     * library catalogItemId. Compare the actual item IDs contained in the offer.
     */
    internal fun filterUnownedPromotions(
        promotions: List<FreeGame>,
        ownedCatalogItemIds: Set<String>
    ): List<FreeGame> = promotions.filterNot { game ->
        game.catalogItemIds.any(ownedCatalogItemIds::contains)
    }

    internal fun parseOwnedCatalogItemIds(payload: String): Set<String> {
        val records = JSONObject(payload).optJSONArray("records") ?: return emptySet()
        val ids = linkedSetOf<String>()
        for (index in 0 until records.length()) {
            val record = records.optJSONObject(index) ?: continue
            record.optString("catalogItemId")
                .takeIf { it.isNotBlank() && it != "null" }?.let(ids::add)
            record.optJSONObject("metadata")?.optString("catalogItemId")
                ?.takeIf { it.isNotBlank() && it != "null" }?.let(ids::add)
        }
        return ids
    }

    /** Extract human-readable library names as a fallback when catalog IDs differ by edition. */
    internal fun parseOwnedCatalogTitles(payload: String): Set<String> {
        val records = JSONObject(payload).optJSONArray("records") ?: return emptySet()
        val titles = linkedSetOf<String>()
        for (index in 0 until records.length()) {
            val record = records.optJSONObject(index) ?: continue
            val metadata = record.optJSONObject("metadata")
            listOf(
                record.optString("title"),
                record.optString("appName"),
                metadata?.optString("title").orEmpty(),
                metadata?.optString("appName").orEmpty()
            ).map(::normalizeGameTitle).filter { it.isNotBlank() }.forEach(titles::add)
        }
        return titles
    }

    internal fun normalizeGameTitle(title: String): String =
        title.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim().replace(Regex("\\s+"), " ")

    internal fun filterOwnedGames(
        promotions: List<FreeGame>,
        ownedCatalogItemIds: Set<String>,
        ownedTitles: Set<String>
    ): List<FreeGame> {
        val byId = promotions.filterNot { game -> game.catalogItemIds.any(ownedCatalogItemIds::contains) }
        val normalizedOwned = ownedTitles.map(::normalizeGameTitle).filter { it.isNotBlank() }.toSet()
        return byId.filterNot { game ->
            val title = normalizeGameTitle(game.title)
            title.isNotBlank() && normalizedOwned.any { owned ->
                title == owned || title.startsWith("$owned ") || owned.startsWith("$title ")
            }
        }
    }

    internal fun parseActiveFreeGames(payload: String, now: Instant): List<FreeGame> {
        val elements = JSONObject(payload).optJSONObject("data")
            ?.optJSONObject("Catalog")?.optJSONObject("searchStore")?.optJSONArray("elements")
            ?: return emptyList()
        val result = mutableListOf<FreeGame>()
        for (index in 0 until elements.length()) {
            val item = elements.optJSONObject(index) ?: continue
            val activeEnd = findActiveFreeOfferEnd(item, now) ?: continue
            val slug = findProductSlug(item) ?: continue
            val title = item.optString("title").ifBlank { "Free Epic game" }
            val offerId = item.optString("id").ifBlank { slug }
            result += FreeGame(
                offerId, title, slug, findCoverUrl(item), activeEnd,
                findCatalogItemIds(item)
            )
        }
        return result.distinctBy { it.id }
    }

    /**
     * Epic's promotion feed has an offer-level id and an items[] array containing
     * the actual catalog products. Keep every item for bundles/editions. The
     * offer id is only a fallback for older/unusual feed records with no items.
     */
    private fun findCatalogItemIds(offer: JSONObject): Set<String> {
        val ids = linkedSetOf<String>()
        val items = offer.optJSONArray("items")
        if (items != null) {
            for (index in 0 until items.length()) {
                val product = items.optJSONObject(index) ?: continue
                product.optString("id")
                    .takeIf { it.isNotBlank() && it != "null" }?.let(ids::add)
            }
        }
        if (ids.isEmpty()) {
            offer.optString("id")
                .takeIf { it.isNotBlank() && it != "null" }?.let(ids::add)
        }
        return ids
    }

    private fun findActiveFreeOfferEnd(item: JSONObject, now: Instant): String? {
        val groups = item.optJSONObject("promotions")?.optJSONArray("promotionalOffers") ?: return null
        for (groupIndex in 0 until groups.length()) {
            val offers = groups.optJSONObject(groupIndex)?.optJSONArray("promotionalOffers") ?: continue
            for (offerIndex in 0 until offers.length()) {
                val offer = offers.optJSONObject(offerIndex) ?: continue
                val discount = offer.optJSONObject("discountSetting")?.optInt("discountPercentage", -1) ?: -1
                if (discount != 0) continue
                val start = runCatching { Instant.parse(offer.optString("startDate")) }.getOrNull() ?: continue
                val end = runCatching { Instant.parse(offer.optString("endDate")) }.getOrNull() ?: continue
                if (!now.isBefore(start) && now.isBefore(end)) return end.toString()
            }
        }
        return null
    }

    private fun findProductSlug(item: JSONObject): String? {
        val mappings = item.optJSONObject("catalogNs")?.optJSONArray("mappings")
        if (mappings != null) {
            for (index in 0 until mappings.length()) {
                val slug = mappings.optJSONObject(index)?.optString("pageSlug")
                    ?.takeIf { it.isNotBlank() && it != "null" }
                if (slug != null) return slug
            }
        }
        return item.optString("productSlug").takeIf { it.isNotBlank() && it != "null" }
    }

    private fun findCoverUrl(item: JSONObject): String? {
        val images = item.optJSONArray("keyImages") ?: return null
        for (type in listOf("DieselGameBoxTall", "OfferImageWide", "Thumbnail")) {
            for (index in 0 until images.length()) {
                val image = images.optJSONObject(index) ?: continue
                if (image.optString("type") == type) {
                    return image.optString("url").takeIf { it.startsWith("https://") }
                }
            }
        }
        return null
    }
}
