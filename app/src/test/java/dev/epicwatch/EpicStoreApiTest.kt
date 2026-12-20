package dev.epicwatch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class EpicStoreApiTest {
    private val now = Instant.parse("2026-01-15T12:00:00Z")

    @Test
    fun includesOnlyCurrentlyActiveFreePromotions() {
        val games = EpicStoreApi.parseActiveFreeGames(fixture, now)

        assertEquals(listOf("active-game-offer"), games.map { it.id })
        assertEquals("A Free Game", games.single().title)
        assertEquals("a-free-game", games.single().slug)
        assertEquals("https://cdn.example.test/cover.jpg", games.single().imageUrl)
        assertEquals("2026-01-15T20:00:00Z", games.single().endDate)
        assertEquals(setOf("active-catalog-item"), games.single().catalogItemIds)
    }

    @Test
    fun returnsEmptyListForUnexpectedFeedShape() {
        assertEquals(emptyList<FreeGame>(), EpicStoreApi.parseActiveFreeGames("{}", now))
    }

    @Test
    fun ignoresNonHttpsArtwork() {
        val payload = fixture.replace(
            "https://cdn.example.test/cover.jpg",
            "http://cdn.example.test/cover.jpg"
        )
        val games = EpicStoreApi.parseActiveFreeGames(payload, now)

        assertNull(games.single().imageUrl)
    }

    @Test
    fun parsesCatalogItemIdsFromLibraryRecords() {
        val payload = """
            {
              "records": [
                {"catalogItemId": "owned-one"},
                {"metadata": {"catalogItemId": "owned-two"}},
                {"id": "not-a-catalog-id"}
              ],
              "responseMetadata": {"nextCursor": null}
            }
        """.trimIndent()

        assertEquals(setOf("owned-one", "owned-two"), EpicStoreApi.parseOwnedCatalogItemIds(payload))
    }

    @Test
    fun filtersByOfferProductIdRatherThanStorefrontOfferId() {
        val promotions = listOf(
            FreeGame(
                id = "offer-id-for-deluxe-giveaway",
                title = "Skull and Bones Deluxe Edition",
                slug = "skull-and-bones",
                imageUrl = null,
                endDate = null,
                catalogItemIds = setOf("base-catalog-id", "deluxe-catalog-id")
            ),
            FreeGame("new-offer", "New", "new", null, null, setOf("new-catalog-id"))
        )

        assertEquals(
            listOf("new-offer"),
            EpicStoreApi.filterUnownedPromotions(
                promotions,
                setOf("deluxe-catalog-id")
            ).map { it.id }
        )
    }

    @Test
    fun filtersOnlyGamesAlreadyInTheLibrary() {
        val promotions = listOf(
            FreeGame("owned-id", "Owned", "owned", null, null),
            FreeGame("new-id", "New", "new", null, null)
        )

        assertEquals(
            listOf("new-id"),
            EpicStoreApi.filterUnownedPromotions(promotions, setOf("owned-id")).map { it.id }
        )
    }

    @Test
    fun parsesOwnedLibraryTitlesWithoutChangingThem() {
        val payload = """
            {
              "records": [
                {"title": "Hades II"},
                {"metadata": {"title": "Control Ultimate Edition"}}
              ]
            }
        """.trimIndent()
        assertEquals(
            setOf("Hades II", "Control Ultimate Edition"),
            EpicStoreApi.parseOwnedCatalogTitles(payload)
        )
    }

    @Test
    fun filtersOwnedGamesByExactTitleIgnoringCase() {
        val promotions = listOf(
            FreeGame("owned", "Control", "control", null, null),
            FreeGame("new", "Hades II", "hades-2", null, null),
            FreeGame("other", "Alan Wake 2", "alan-wake-2", null, null)
        )
        assertEquals(
            listOf("other"),
            EpicStoreApi.filterOwnedGames(
                promotions,
                emptySet(),
                setOf("cOnTrOl", "HADES II")
            ).map { it.id }
        )
    }

    @Test
    fun doesNotTreatEditionSuffixesOrSimilarTitlesAsExactMatches() {
        val promotions = listOf(
            FreeGame("base", "Control", "control", null, null),
            FreeGame("deluxe", "Control Ultimate Edition", "control-ultimate", null, null),
            FreeGame("numbered", "Control 2", "control-2", null, null),
            FreeGame("punctuation", "Hades-II", "hades-ii", null, null)
        )
        assertEquals(
            listOf("base", "numbered", "punctuation"),
            EpicStoreApi.filterOwnedGames(
                promotions,
                emptySet(),
                setOf("Control Ultimate Edition", "Hades II")
            ).map { it.id }
        )
    }

    @Test
    fun malformedLibraryResponseDoesNotInventOwnership() {
        assertEquals(emptySet<String>(), EpicStoreApi.parseOwnedCatalogItemIds("{}"))
    }

    private val fixture = """
        {
          "data": {
            "Catalog": {
              "searchStore": {
                "elements": [
                  {
                    "id": "active-game-offer",
                    "title": "A Free Game",
                    "items": [{"id": "active-catalog-item"}],
                    "catalogNs": {"mappings": [{"pageSlug": "a-free-game"}]},
                    "keyImages": [
                      {"type": "DieselGameBoxTall", "url": "https://cdn.example.test/cover.jpg"}
                    ],
                    "promotions": {
                      "promotionalOffers": [{
                        "promotionalOffers": [{
                          "startDate": "2026-01-15T10:00:00Z",
                          "endDate": "2026-01-15T20:00:00Z",
                          "discountSetting": {"discountPercentage": 0}
                        }]
                      }]
                    }
                  },
                  {
                    "id": "expired-game",
                    "title": "Expired Game",
                    "productSlug": "expired-game",
                    "promotions": {
                      "promotionalOffers": [{
                        "promotionalOffers": [{
                          "startDate": "2026-01-15T08:00:00Z",
                          "endDate": "2026-01-15T11:00:00Z",
                          "discountSetting": {"discountPercentage": 0}
                        }]
                      }]
                    }
                  },
                  {
                    "id": "upcoming-game",
                    "title": "Upcoming Game",
                    "productSlug": "upcoming-game",
                    "promotions": {
                      "promotionalOffers": [{
                        "promotionalOffers": [{
                          "startDate": "2026-01-15T13:00:00Z",
                          "endDate": "2026-01-15T22:00:00Z",
                          "discountSetting": {"discountPercentage": 0}
                        }]
                      }]
                    }
                  },
                  {
                    "id": "discounted-game",
                    "title": "Not Free",
                    "productSlug": "not-free",
                    "promotions": {
                      "promotionalOffers": [{
                        "promotionalOffers": [{
                          "startDate": "2026-01-15T10:00:00Z",
                          "endDate": "2026-01-15T20:00:00Z",
                          "discountSetting": {"discountPercentage": 25}
                        }]
                      }]
                    }
                  }
                ]
              }
            }
          }
        }
    """.trimIndent()
}
