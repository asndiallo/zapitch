package app.zapitch.domain

import app.zapitch.domain.catalog.FoldedText
import kotlin.test.Test
import kotlin.test.assertEquals

class FoldedTextTest {
    @Test
    fun lowersCaseAndDropsAccentsAsTyped() {
        assertEquals("pokemon", FoldedText.of("Pokémon"))
        assertEquals("ete indien", FoldedText.of("ÉTÉ INDIEN"))
        assertEquals("manana", FoldedText.of("mañana"))
        assertEquals("lodz", FoldedText.of("Łódź"))
        assertEquals("istanbul", FoldedText.of("İstanbul"))
        assertEquals("cocuk", FoldedText.of("Çocuk"))
    }

    @Test
    fun writesLigaturesAsTwoLetters() {
        assertEquals("strasse", FoldedText.of("Straße"))
        assertEquals("oeuvre", FoldedText.of("Œuvre"))
    }

    @Test
    fun keepsOtherScriptsInLowerCaseAndEverythingElse() {
        assertEquals("новости 24/7", FoldedText.of("НОВОСТИ 24/7"))
        assertEquals("live: f1 | sky_sports %", FoldedText.of("LIVE: F1 | Sky_Sports %"))
    }
}
