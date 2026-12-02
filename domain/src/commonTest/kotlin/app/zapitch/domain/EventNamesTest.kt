package app.zapitch.domain

import app.zapitch.domain.catalog.EventNames
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

class EventNamesTest {
    /** The check that spares most names the regular expression must never turn away one it would match. */
    @Test
    fun skipsOnlyNamesThePatternCannotMatch() {
        val random = Random(42)
        val names = List(50_000) { List(random.nextInt(1, 8)) { pieces.random(random) }.joinToString("") }
        names
            .filter { EventNames.pattern.containsMatchIn(it) }
            .forEach { assertTrue(EventNames.mayBeEvent(it), "\"$it\"") }
    }

    private val pieces =
        listOf(
            "v",
            "V",
            "vs",
            "VS.",
            "tv",
            "TV",
            "é",
            "_",
            " ",
            " @ ",
            "@",
            "1",
            "12:30",
            "2026-11-29",
            "7pm",
            "7 PM",
            "EXCLUSIVE",
            "exclusive",
            "ppv",
            "PPV",
            "ᴾᴾⱽ",
            "event",
            "Events",
            "٣",
            "Bills",
            "Jets",
            ":",
            "-",
            "|",
        )
}
