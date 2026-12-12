package dev.epicwatch

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.time.Instant

object EpicStoreApi {
    private val client = OkHttpClient()
    private const val FEED =
        "https://store-site-backend-static-ipv4.ak.epicgames.com/freeGamesPromotions" +
        "?locale=en-US&country=SK&allowCountries=SK"

    fun getActiveFreeGames(): List<FreeGame> {
        val request = Request.Builder().url(FEED)
            .header("User-Agent", "EpicWatch-Android/0.1")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Epic storefront returned HTTP ${response.code}")
            val json = JSONObject(response.body?.string() ?: error("Empty response"))
            val elements = json.optJSONObject("data")?.optJSONObject("Catalog")
                ?.optJSONObject("searchStore")?.optJSONArray("elements") ?: return emptyList()
            val now = Instant.now()
            val result = mutableListOf<FreeGame>()

            for (i in 0 until elements.length()) {
                val item = elements.optJSONObject(i) ?: continue
                val promos = item.optJSONObject("promotions") ?: continue
                val groups = promos.optJSONArray("promotionalOffers") ?: continue
                var endDate: String? = null

                for (g in 0 until groups.length()) {
                    val offers = groups.optJSONObject(g)?.optJSONArray("promotionalOffers") ?: continue
                    for (o in 0 until offers.length()) {
                        val offer = offers.optJSONObject(o) ?: continue
                        val discount = offer.optJSONObject("discountSetting")
                            ?.optInt("discountPercentage", -1) ?: -1
                        if (discount != 0) continue
                        val start = runCatching { Instant.parse(offer.optString("startDate")) }.getOrNull()
                        val end = runCatching { Instant.parse(offer.optString("endDate")) }.getOrNull()
                        if (start != null && end != null && !now.isBefore(start) && now.isBefore(end)) {
                            endDate = end.toString()
                            break
                        }
                    }
                    if (endDate != null) break
                }
                if (endDate == null) continue

                val mappings = item.optJSONObject("catalogNs")?.optJSONArray("mappings")
                val slug = mappings?.let { arr ->
                    (0 until arr.length()).firstNotNullOfOrNull { index ->
                        arr.optJSONObject(index)?.optString("pageSlug")?.takeIf { it.isNotBlank() && it != "null" }
                    }
                } ?: item.optString("productSlug").takeIf { it.isNotBlank() } ?: continue

                val images = item.optJSONArray("keyImages")
                val preferred = listOf("DieselGameBoxTall", "OfferImageWide", "Thumbnail")
                var cover: String? = null
                if (images != null) {
                    for (type in preferred) {
                        for (j in 0 until images.length()) {
                            val image = images.optJSONObject(j) ?: continue
                            if (image.optString("type") == type) {
                                cover = image.optString("url").takeIf { it.startsWith("https://") }
                                if (cover != null) break
                            }
                        }
                        if (cover != null) break
                    }
                }
                val title = item.optString("title").ifBlank { "Free Epic game" }
                val id = item.optString("id").ifBlank { slug }
                result += FreeGame(id, title, slug, cover, endDate)
            }
            return result.distinctBy { it.id }
        }
    }
}
