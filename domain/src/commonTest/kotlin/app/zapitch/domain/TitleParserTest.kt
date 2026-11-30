package app.zapitch.domain

import app.zapitch.domain.model.Progress
import app.zapitch.domain.ondemand.TitleParser
import kotlin.test.Test
import kotlin.test.assertEquals

class TitleParserTest {
    private fun assertTitle(
        text: String,
        name: String,
        year: Int?,
        quality: String = "",
    ) = assertEquals(TitleParser.Result(name, year, quality), TitleParser.parse(text), text)

    @Test
    fun readsNameYearAndQuality() {
        assertTitle("EN - Toy Story 5 4K (2026)", "Toy Story 5", 2026, "4K")
        assertTitle("EN - Elio 4K (2025) PIXAR", "Elio PIXAR", 2025, "4K")
        assertTitle("NL - 'ALLO 'ALLO! (1984)", "'ALLO 'ALLO!", 1984)
        assertTitle("4K-FR - Dune (2021)", "Dune", 2021)
        assertTitle("|EN| Alien FHD", "Alien", null, "FHD")
        assertTitle("Heat (1995)", "Heat", 1995)
    }

    @Test
    fun keepsWhatLooksLikeNoise() {
        assertTitle("2012 (2009)", "2012", 2009)
        assertTitle("X-Men - Apocalypse", "X-Men - Apocalypse", null)
        assertTitle("WALL-E (2008)", "WALL-E", 2008)
        assertTitle("EN - (2020)", "EN - (2020)", 2020)
        assertTitle("HD (2023)", "HD", 2023)
        assertTitle("Blade Runner 2049 (2017)", "Blade Runner 2049", 2017)
    }

    @Test
    fun progressKnowsWhenItIsWorthResuming() {
        assertEquals(false, Progress(10_000, 6_000_000).started)
        assertEquals(true, Progress(60_000, 6_000_000).started)
        assertEquals(false, Progress(5_000_000, 6_000_000).finished)
        assertEquals(true, Progress(5_600_000, 6_000_000).finished)
        assertEquals(false, Progress(60_000, 0).finished)
    }
}
