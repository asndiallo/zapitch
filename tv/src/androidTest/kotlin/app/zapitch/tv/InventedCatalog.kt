package app.zapitch.tv

import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogProgramme
import app.zapitch.domain.model.CatalogTitle
import app.zapitch.domain.model.Programme
import kotlin.random.Random

/**
 * Films, shows and guides at a large provider's size, for measuring. Public playlists have channels but no titles or
 * programmes, so these are made up, the same on every run. Names mix languages and accents as providers' lists do.
 */
internal class InventedCatalog(
    seed: Int = 42,
) {
    private val random = Random(seed)

    fun categories(
        count: Int,
        prefix: String,
    ): List<CatalogCategory> =
        List(count) {
            val language = LANGUAGES[it % LANGUAGES.size]
            CatalogCategory("$prefix$it", "$language| ${words(1, 2).uppercase()}", language)
        }

    /** As providers write films: language, name, year and sometimes a quality. */
    fun movies(
        firstId: Long,
        count: Int,
        categories: List<CatalogCategory>,
    ): List<CatalogTitle> =
        List(count) {
            val category = categories[random.nextInt(categories.size)]
            val year = 1950 + random.nextInt(76)
            val quality = QUALITIES[random.nextInt(QUALITIES.size)]
            val name = "${category.group} - ${words(1, 4)} ($year)" + if (quality.isEmpty()) "" else " $quality"
            CatalogTitle(
                firstId + it,
                listOf(category.id),
                name,
                "http://posters.example/${firstId + it}.jpg",
                year,
                rating(),
                quality,
                "mkv",
            )
        }

    fun shows(
        firstId: Long,
        count: Int,
        categories: List<CatalogCategory>,
    ): List<CatalogTitle> =
        List(count) {
            val category = categories[random.nextInt(categories.size)]
            CatalogTitle(
                firstId + it,
                listOf(category.id),
                words(1, 4),
                "http://posters.example/s${firstId + it}.jpg",
                1980 + random.nextInt(46),
                rating(),
                genre = "${pick(GENRES)} / ${pick(GENRES)}",
            )
        }

    /**
     * A channel's programmes from [fromMillis] to [toMillis], back to back, from a few minutes to two hours. Each channel
     * repeats its own few shows, as real guides do: in UK and French guides about a fifth of titles are different.
     */
    fun programmes(
        guideId: String,
        fromMillis: Long,
        toMillis: Long,
    ): List<CatalogProgramme> {
        val shows = List(SHOWS_PER_CHANNEL) { programmeTitle() }
        val programmes = ArrayList<CatalogProgramme>()
        var start = fromMillis - random.nextLong(HOUR_MILLIS)
        while (start < toMillis) {
            val end = start + LENGTHS_MINUTES[random.nextInt(LENGTHS_MINUTES.size)] * MINUTE_MILLIS
            val title = if (random.nextInt(5) == 0) programmeTitle() else pick(shows)
            programmes += CatalogProgramme(guideId, Programme(title, words(12, 30) + ".", start, end))
            start = end
        }
        return programmes
    }

    private fun programmeTitle(): String =
        when (random.nextInt(4)) {
            0 -> pick(SHOWS_ON_AIR)
            1 -> "${pick(SHOWS_ON_AIR)}: ${words(1, 3)}"
            else -> words(1, 4)
        }

    private fun rating(): Double? = if (random.nextInt(5) == 0) null else (30 + random.nextInt(65)) / 10.0

    private fun words(
        least: Int,
        most: Int,
    ): String =
        List(least + random.nextInt(most - least + 1)) { pick(WORDS) }
            .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }

    private fun <T> pick(from: List<T>): T = from[random.nextInt(from.size)]

    private companion object {
        const val SHOWS_PER_CHANNEL = 8
        const val MINUTE_MILLIS = 60_000L
        const val HOUR_MILLIS = 60 * MINUTE_MILLIS
        val LENGTHS_MINUTES = listOf(5, 15, 30, 30, 30, 45, 60, 60, 60, 90, 120)
        val LANGUAGES = listOf("EN", "FR", "ES", "DE", "IT", "PT", "TR", "AR", "NL", "PL")
        val QUALITIES = listOf("", "", "", "HD", "FHD", "4K")
        val GENRES =
            listOf(
                "Drama",
                "Comedy",
                "Crime",
                "Thriller",
                "Action",
                "Documentary",
                "Animation",
                "Romance",
                "Horror",
                "Mystery",
                "Family",
                "Comédie",
                "Drame",
                "Acción",
                "Komödie",
            )
        val SHOWS_ON_AIR =
            listOf(
                "News",
                "Evening News",
                "Weather",
                "Sports Center",
                "Live Football",
                "Morning Show",
                "Talk Tonight",
                "Le Journal",
                "Telediario",
                "Tagesschau",
                "Notizie",
                "Movie",
                "Documentary",
                "Kids Club",
                "Music Hits",
            )
        val WORDS =
            listOf(
                "the",
                "of",
                "and",
                "a",
                "night",
                "day",
                "last",
                "first",
                "dark",
                "light",
                "love",
                "war",
                "city",
                "house",
                "road",
                "river",
                "king",
                "queen",
                "man",
                "woman",
                "girl",
                "boy",
                "story",
                "life",
                "dead",
                "world",
                "star",
                "sun",
                "moon",
                "fire",
                "ice",
                "blood",
                "secret",
                "lost",
                "found",
                "wild",
                "home",
                "summer",
                "winter",
                "storm",
                "shadow",
                "heart",
                "black",
                "white",
                "red",
                "blue",
                "golden",
                "silent",
                "hidden",
                "broken",
                "new",
                "old",
                "little",
                "big",
                "great",
                "long",
                "kiss",
                "game",
                "dream",
                "island",
                "ocean",
                "mountain",
                "garden",
                "street",
                "money",
                "power",
                "time",
                "family",
                "brothers",
                "sisters",
                "father",
                "mother",
                "daughter",
                "son",
                "friends",
                "enemy",
                "hunter",
                "doctor",
                "detective",
                "police",
                "school",
                "music",
                "dance",
                "song",
                "planet",
                "space",
                "machine",
                "ghost",
                "angel",
                "devil",
                "la",
                "le",
                "les",
                "de",
                "des",
                "nuit",
                "jour",
                "amour",
                "guerre",
                "ville",
                "maison",
                "été",
                "hiver",
                "cœur",
                "étoile",
                "fête",
                "rêve",
                "frère",
                "sœur",
                "école",
                "el",
                "los",
                "las",
                "noche",
                "día",
                "corazón",
                "canción",
                "niño",
                "año",
                "mañana",
                "señor",
                "der",
                "die",
                "das",
                "und",
                "nacht",
                "tag",
                "liebe",
                "krieg",
                "stadt",
                "haus",
                "straße",
                "mädchen",
                "schön",
                "über",
                "für",
                "il",
                "lo",
                "notte",
                "giorno",
                "città",
                "perché",
                "o",
                "noite",
                "coração",
                "ação",
                "gece",
                "gün",
                "aşk",
                "şehir",
                "çocuk",
                "güzel",
                "kız",
                "noc",
                "dzień",
                "miłość",
                "wojna",
                "zoë",
                "chloé",
                "josé",
                "andré",
                "beyoncé",
                "pokémon",
                "café",
                "naïve",
                "déjà",
                "vu",
                "résumé",
                "señorita",
                "jalapeño",
                "ångström",
            )
    }
}
