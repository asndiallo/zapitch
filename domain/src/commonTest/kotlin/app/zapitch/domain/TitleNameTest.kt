package app.zapitch.domain

import app.zapitch.domain.catalog.TitleName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class TitleNameTest {
    @Test
    fun copiesOfATitleHaveOneKey() {
        val copies =
            listOf(
                "Night Train 2: Lost In The Snow",
                "Night Train 2 Lost in the Snow",
                "Night-Train 2: Lost In The Snow (1992) [MULTI SUB]",
                "Night Train 2 Lost In The Snow JANE DOE, JOHN ROE",
            )
        assertEquals(1, copies.map(TitleName::key).distinct().size)
        assertEquals(TitleName.key("Night Train"), TitleName.key("Night Train 1 (1990)"))
        assertNotEquals(TitleName.key("Night Train"), TitleName.key("Night Train 2"))
        assertNotEquals(TitleName.key("Rocket IV"), TitleName.key("Rocket V"), "one word in capitals is a number")
        assertEquals("nighttrain", TitleName.key("NIGHT TRAIN"), "all in capitals, there are no actors")
        assertEquals("ete", TitleName.key("Été"))
    }

    @Test
    fun aSeriesIsWhatComesBeforeANumberOrASubtitle() {
        val starts =
            mapOf(
                "Night-Train: Far From Home" to "Night-Train",
                "Night Train 3 The Reckoning" to "Night Train",
                "Night Train Part II" to "Night Train",
                "Night Train Part Two" to "Night Train",
                "Night Train - Reloaded" to "Night Train",
                "Night Train IV" to "Night Train",
                "Night Train" to "Night Train",
                "The Part You Play" to "The Part You Play",
            )
        starts.forEach { (name, start) -> assertEquals(start, TitleName.series(name)?.start, name) }
        val series = checkNotNull(TitleName.series("Night-Train: Far From Home"))
        assertEquals(true, "Night Train 2" in series)
        assertEquals(false, "Night Trainers" in series)
    }

    @Test
    fun aVeryShortNameTellsNoSeries() {
        listOf("24", "Up", "It: Chapter Two", "1917", "").forEach { assertNull(TitleName.series(it), it) }
    }
}
