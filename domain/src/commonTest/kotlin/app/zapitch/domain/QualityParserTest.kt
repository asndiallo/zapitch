package app.zapitch.domain

import app.zapitch.domain.catalog.QualityParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class QualityParserTest {
    private fun stem(name: String) = QualityParser.parse(name).stem

    private fun label(name: String) = QualityParser.parse(name).label

    @Test
    fun qualitiesOfOneStationShareAStem() {
        val stations =
            listOf(
                listOf("FR| TF1 4K", "FR| TF1 HD ᴿᴬᵂ", "FR| TF1 FHD", "FR| TF1", "FR|  TF1 HEVC"),
                listOf("GR| NOVA SPORTS 4 ᴴᴰ", "GR| NOVA SPORTS 4 SD"),
                listOf("1+1 (720p)", "1+1 (1080p)", "1+1"),
                listOf("NL| ZIGGO SPORT ULTRA 4K", "NL| ZIGGO SPORT ᵁᴸᵀᴿᴬ ᴿᴬᵂ"),
                listOf("UK| BBC 4 / CBEEBIES HD", "UK| BBC 4/CBEEBIES HEVC"),
            )
        stations.forEach { names -> assertEquals(1, names.map(::stem).toSet().size, names.toString()) }
    }

    @Test
    fun differentStationsStayApart() {
        val names =
            listOf(
                "ESPN HD",
                "ESPN 2 HD",
                "ESPN+ HD",
                "ESPN EAST HD",
                "ESPN WEST HD",
                "ESPN ² HD",
                "ESPN +1 HD",
                "ESPN BK HD",
                "HDNET",
                "ESPN VIP",
            )
        assertEquals(names.size, names.map(::stem).toSet().size, names.map(::stem).toString())
    }

    @Test
    fun raisedNumbersAreNotChannelNumbers() {
        assertNotEquals(stem("NL| ZIGGO SPORT HD ²"), stem("NL| ZIGGO SPORT 2 HD"))
    }

    @Test
    fun labelsListEveryQualityWord() {
        assertEquals("FHD RAW", label("FR| TF1 FHD ᴿᴬᵂ"))
        assertEquals("60FPS", label("MAX ⁶⁰ᶠᵖˢ"))
        assertEquals("", label("ESPN"))
    }

    @Test
    fun titlesKeepTheirCaseAndDropEmptyBrackets() {
        assertEquals("Das Erste", QualityParser.parse("Das Erste (1080p)").title)
        assertEquals("US| NESN", QualityParser.parse("US|  NESN HD ").title)
    }

    @Test
    fun ranksBestFirst() {
        val names = listOf("A 4K", "A FHD", "A FHD RAW", "A HD", "A 8K", "A", "A SD", "A LQ")
        assertEquals(names, names.shuffled().sortedByDescending { QualityParser.parse(it).rank })
    }
}
