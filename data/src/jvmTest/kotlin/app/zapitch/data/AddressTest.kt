package app.zapitch.data

import app.zapitch.data.portal.PortalAddress
import app.zapitch.data.provider.CategoryGrouper
import app.zapitch.data.xtream.ServerAddress
import app.zapitch.data.xtream.XtreamLink
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.model.StreamSpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

class AddressTest {
    @Test
    fun groupsCategoriesByPrefixOrFirstWord() {
        val expected =
            mapOf(
                "US| SPORTS NETWORK" to "US",
                "SWEDEN SPORT HD & HEVC" to "SWEDEN",
                "24/7 SHOWS VIP" to "24/7",
                "|UK| NEWS" to "UK",
                "  " to "OTHER",
            )
        assertEquals(expected, expected.mapValues { CategoryGrouper.groupOf(it.key) })
    }

    @Test
    fun keepsPlaylistGroupsWhole() {
        val expected = mapOf("United States" to "UNITED STATES", "US| News" to "US", "" to "OTHER")
        assertEquals(expected, expected.mapValues { CategoryGrouper.groupOfPlaylistGroup(it.key) })
    }

    @Test
    fun prefersHttpsWhenNoSchemeIsGiven() {
        assertEquals(
            listOf("https://a.b", "http://a.b"),
            ServerAddress.candidates("a.b/player_api.php?username=x"),
        )
        assertEquals(listOf("http://a.b:80"), ServerAddress.candidates(" http://a.b:80/ "))
    }

    @Test
    fun rejectsInvalidAddresses() {
        listOf("", "ftp://a.b", "a b", "http://").forEach { input ->
            assertFailsWith<ProviderException.InvalidAddress>(input) { ServerAddress.candidates(input) }
        }
    }

    @Test
    fun recognizesXtreamPlaylistLinks() {
        assertEquals(
            ProviderAccount.Xtream("http://a.b:80", "u", "p w"),
            XtreamLink.parse("http://a.b:80/get.php?username=u&password=p%20w&type=m3u_plus"),
        )
        listOf("http://a.b/list.m3u", "http://a.b/get.php?username=u", "http://a.b/forget.php?username=u&password=p")
            .forEach { assertNull(XtreamLink.parse(it), it) }
    }

    @Test
    fun findsPortalEndpoints() {
        listOf("http://a.b/c/", "http://a.b/c/index.html", "http://a.b/portal.php", "http://a.b").forEach {
            assertEquals("http://a.b/portal.php", PortalAddress.endpoints(it).first(), it)
        }
        assertEquals(
            "http://a.b/stalker_portal/server/load.php",
            PortalAddress.endpoints("http://a.b/stalker_portal/c/")[1],
        )
    }

    @Test
    fun normalizesMacAddresses() {
        listOf("00:1a:79:aa:bb:cc", "001A79AABBCC", "00-1a-79-AA-BB-CC").forEach {
            assertEquals("00:1A:79:AA:BB:CC", PortalAddress.normalizeMac(it))
        }
        listOf("", "00:1A:79", "zz:1A:79:AA:BB:CC").forEach {
            assertFailsWith<ProviderException.InvalidLogin>(it) { PortalAddress.normalizeMac(it) }
        }
    }

    @Test
    fun accountsNeverPrintLogins() {
        val accounts =
            listOf(
                ProviderAccount.Xtream("s3cret", "s3cret", "s3cret"),
                ProviderAccount.M3u("s3cret"),
                ProviderAccount.Portal("s3cret", "s3cret"),
                StreamSpec("s3cret"),
                StreamLocation("s3cret"),
            )
        assertFalse("s3cret" in accounts.toString())
    }
}
