package dev.epicwatch

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.time.Instant

/**
 * Thin client for Epic's public storefront promotions feed.
 *
 * The endpoint is not a documented public API, so parsing is deliberately defensive:
 * missing or malformed catalog entries are skipped rather than failing the whole poll.
 */
object EpicStoreApi {
    private val client = OkHttpClient()
    private const val FEED =
        "https://store-site-backend-static-ipv4.ak.epicgames.com/freeGamesPromotions" +
        "?locale=en-US&country=SK&allowCountries=SK"

    fun getActiveFreeGames(): List<FreeGame> {
        val request = Request.Builder()
            .url(FEED)
            .header("User-Agent", "EpicWatch-Android/0.2")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("Epic storefront returned HTTP ${response.code}")
            }
            val body = response.body?.string() ?: error("Epic returned an empty response")
            return parseActiveFreeGames(body, Instant.now())
        }
    }

    internal fun parseActiveFreeGames(payload: String, now: Instant): List<FreeGame> {
        val elements = JSONObject(payload)
            .optJSONObject("data")
            ?.optJSONObject("Catalog")
            ?.optJSONObject("searchStore")
            ?.optJSONArray("elements")
            ?: return emptyList()

        val result = mutableListOf<FreeGame>()
        for (index in 0 until elements.length()) {
            val item = elements.optJSONObject(index) ?: continue
            val activeEnd = findActiveFreeOfferEnd(item, now) ?: continue
            val slug = findProductSlug(item) ?: continue
            val title = item.optString("title").ifBlank { "Free Epic game" }
            val id = item.optString("id").ifBlank { slug }

            result += FreeGame(
                id = id,
                title = title,
                slug = slug,
                imageUrl = findCoverUrl(item),
                endDate = activeEnd
            )
        }
        return result.distinctBy { it.id }
    }

    private fun findActiveFreeOfferEnd(item: JSONObject, now: Instant): String? {
        val groups = item.optJSONObject("promotions")
            ?.optJSONArray("promotionalOffers") ?: return null

        for (groupIndex in 0 until groups.length()) {
            val offers = groups.optJSONObject(groupIndex)
                ?.optJSONArray("promotionalOffers") ?: continue
            for (offerIndex in 0 until offers.length()) {
                val offer = offers.optJSONObject(offerIndex) ?: continue
                val discount = offer.optJSONObject("discountSetting")
                    ?.optInt("discountPercentage", -1) ?: -1
                if (discount != 0) continue

                val start = runCatching {
                    Instant.parse(offer.optString("startDate"))
                }.getOrNull() ?: continue
                val end = runCatching {
                    Instant.parse(offer.optString("endDate"))
                }.getOrNull() ?: continue

                if (!now.isBefore(start) && now.isBefore(end)) return end.toString()
            }
        }
        return null
    }

    private fun findProductSlug(item: JSONObject): String? {
        val mappings = item.optJSONObject("catalogNs")?.optJSONArray("mappings")
        if (mappings != null) {
            for (index in 0 until mappings.length()) {
                val slug = mappings.optJSONObject(index)
                    ?.optString("pageSlug")
                    ?.takeIf { it.isNotBlank() && it != "null" }
                if (slug != null) return slug
            }
        }
        return item.optString("productSlug").takeIf { it.isNotBlank() && it != "null" }
    }

    private fun findCoverUrl(item: JSONObject): String? {
        val images = item.optJSONArray("keyImages") ?: return null
        val preferredTypes = listOf("DieselGameBoxTall", "OfferImageWide", "Thumbnail")
        for (type in preferredTypes) {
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
