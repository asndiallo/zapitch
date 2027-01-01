package app.zapitch.domain

import app.zapitch.domain.catalog.ChannelWords
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ChannelWordsTest {
    private fun mistakes(
        typed: String,
        name: String,
    ) = assertNotNull(ChannelWords.of(typed), typed).mistakesIn(name)

    @Test
    fun accentsMarksAndSpacesAreNoMistakes() {
        val same =
            listOf(
                "télé" to "FR| TELE MONTE CARLO",
                "sénégal" to "SEN| RTJ SENEGAL",
                "burkinabe" to "AFR| CANAL 3 BURKINABé",
                "skysports" to "4K| SKY SPORTS F1 UHD",
                "natgeo" to "AT| NAT GEO WILD HD",
                "euro sport" to "BE| EUROSPORT 1 HD",
                "dazn1" to "BE| DAZN 1 (WALLONIE)",
            )
        for ((typed, name) in same) assertEquals(0, mistakes(typed, name), "$typed in $name")
    }

    @Test
    fun plusIsItsSign() {
        for (typed in listOf("canal plus", "canalplus", "canal+")) {
            assertEquals(0, mistakes(typed, "FR| CANAL+ SPORT"), typed)
        }
        assertEquals(0, mistakes("canal plus", "MXC| CANAL 6 PLUS"))
        assertNull(mistakes("canal plus", "AFR| CANAL 2 INTERNATIONAL"))
    }

    @Test
    fun mistypedWordsAreFoundAndCounted() {
        assertEquals(1, mistakes("bein sprots", "AR| BEIN SPORTS 1 HD"))
        assertEquals(1, mistakes("al jazera", "AR| AL JAZEERA ENGLISH"))
        assertEquals(1, mistakes("dazn1", "BE| DAZN 2"))
        assertNull(mistakes("bein sprots 2", "AR| BEIN SPORTS 1 HD"))
        assertNull(mistakes("tf1", "FR| TF2"))
    }

    @Test
    fun shortWordsAreNotJoinedAcrossOthers() {
        assertNull(mistakes("rte", "BAR TELE"))
        assertNull(ChannelWords.of("  "))
    }
}
