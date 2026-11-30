package app.zapitch.domain

import app.zapitch.domain.catalog.GroupPrefix
import app.zapitch.domain.catalog.Sections
import app.zapitch.domain.catalog.VariantClassifier
import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogChannel
import app.zapitch.domain.model.Section
import app.zapitch.domain.model.StreamSpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class CatalogRulesTest {
    private val classifier =
        VariantClassifier(
            listOf(
                CatalogCategory("us4k", "US| 4K", "US"),
                CatalogCategory("ushd", "US| HD", "US"),
                CatalogCategory("uk", "UK| HD", "UK"),
                CatalogCategory("ppv", "US| ESPN+ PPV", "US"),
            ),
        )

    private fun variant(
        name: String,
        category: String,
    ) = classifier.classify(CatalogChannel(1, listOf(category), name, stream = StreamSpec("x"))).variant

    @Test
    fun stationsSpanCategoriesOfOneCountryOnly() {
        assertEquals(variant("FOX 4K", "us4k")?.stem, variant("FOX HD", "ushd")?.stem)
        assertNotEquals(variant("FOX HD", "ushd")?.stem, variant("FOX HD", "uk")?.stem)
    }

    @Test
    fun eventsAreNeverGrouped() {
        val events =
            listOf(
                "Wild vs Bruins HD",
                "Canucks @ Bruins",
                "NHL | 01 - 2pm Wild",
                "Race 19:00",
                "X (2026-11-29 10:00:00)",
                "LIVE | Italy v Spain",
            )
        events.forEach { assertNull(variant(it, "ushd"), it) }
        assertNull(variant("ESPN+ 041 HD", "ppv"))
    }

    @Test
    fun nothingLeftAfterQualityIsNotAName() {
        assertNull(variant("4K UHD", "us4k"))
    }

    @Test
    fun sortsCategoriesIntoSections() {
        val sports =
            listOf(
                "US| SPORTS NETWORK",
                "PL| SPORTOWE",
                "PT| DESPORTO",
                "FR| EUROSPORTS 360",
                "EXYU| SPORTSKI KANALI",
                "US| NBA PACKAGE",
                "ES| M+ LIGA DE CAMPEONES VIP",
                "AR| FOOTBALL ᴾᴾⱽ",
                "US| ESPN+ PPV",
                "Sports",
                "LAT| FÚTBOL",
            )
        val other = listOf("US| NEWS NETWORK", "FR| FRANCE HD", "24/7 SHOWS VIP", "UK| KIDS", "US| TRANSPORT", "Movies")
        sports.forEach { assertEquals(Section.Sports, Sections.of(it), it) }
        other.forEach { assertEquals(Section.LiveTv, Sections.of(it), it) }
    }

    @Test
    fun dropsTheCountryOnlyWhereItIsAPrefix() {
        assertEquals("NEWS NETWORK", GroupPrefix.remove("US| NEWS NETWORK", "US"))
        assertEquals("DRAMA", GroupPrefix.remove("|EN| DRAMA", "EN"))
        assertEquals("Example 1", GroupPrefix.remove("US|  Example 1", "US"))
        listOf("USA Network", "US NEWS", "US|", "UK| NEWS").forEach { assertEquals(it, GroupPrefix.remove(it, "US")) }
        assertEquals("US| NEWS", GroupPrefix.remove("US| NEWS", null))
    }
}
