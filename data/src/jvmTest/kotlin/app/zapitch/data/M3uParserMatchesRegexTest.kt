package app.zapitch.data

import app.zapitch.data.m3u.M3uParser
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Playlist lines were read with regular expressions, then scanned by hand to spare memory on large playlists. This
 * keeps the regular expressions as the reference, and checks the scanner reads entries exactly as they did.
 */
class M3uParserMatchesRegexTest {
    @Test
    fun readsEntriesAsTheRegularExpressionsDid() {
        val random = Random(42)
        val entries = edgeCases + List(20_000) { randomInfo(random) to urls.random(random) }
        entries.forEach { (info, url) ->
            val lines = sequenceOf("#EXTM3U", "#EXTINF:$info", url)
            assertEquals(
                Reference.read(info, url),
                M3uParser.parse(lines).firstOrNull()?.let(::summary),
                "$info / $url",
            )
        }
    }

    private fun summary(entry: app.zapitch.data.m3u.M3uEntry): List<Any?> =
        listOf(entry.name, entry.groups, entry.guideId, entry.logoUrl, entry.headers.userAgent, entry.headers.referrer)

    private val edgeCases =
        listOf(
            "-1 tvg-id=\"a\" group-title=\"US| NEWS\",Harbor News" to "http://s/1.ts",
            "-1 tvg-name=\"Toy, Story\",Toy, Story" to "http://s/movie/u/p/1.mkv",
            "-1,Film" to "http://s/1.MP4?token=x",
            "-1,Film" to "http://s/1.mp4x",
            "-1,Film" to "http://s/1.mp4.ts",
            "-1,Show" to "http://s/SERIES/1.ts",
            "-1 a=\"unclosed,Name" to "http://s/1.ts",
            "-1 =\"x\",Name" to "http://s/1.ts",
            "-1 a-b_c=\"\" A=\"1\" a=\"2\",Name" to "http://s/1.ts",
            "-1 x=y a=\"v\",Name" to "http://s/1.ts",
            "-1 tvg-name=\"Only attribute\"," to "http://s/1.ts",
            "-1 http-user-agent=\"UA\" http-referrer=\" R \",Name" to "http://s/1.ts",
            "-1 tvg-logo=\"ftp://l\",##### SPORTS #####" to "http://s/1.ts",
        )

    private val pieces =
        listOf(
            "-1",
            " ",
            " ",
            "tvg-id",
            "tvg-name",
            "group-title",
            "tvg-logo",
            "http-user-agent",
            "A_b",
            "=",
            "=\"",
            "\"",
            ",",
            ", ",
            "Harbor",
            "News",
            "US| NEWS",
            ";",
            "é",
            "http://l/a,b.png",
            "x=y",
            "-",
            "_",
            "\"\"",
            "##",
        )

    private val urls =
        listOf(
            "http://s/live/1.ts",
            "http://s/movie/1.ts",
            "http://s/1.mkv",
            "http://s/1.MOV?a=b",
            "http://s/1.avi.m3u8",
            "http://s/series1/x.ts",
            "http://s/a.mp4?x.mp4",
        )

    private fun randomInfo(random: Random): String =
        List(random.nextInt(1, 14)) { pieces.random(random) }.joinToString("")

    /** The rules as they were written before, from the line to the entry's fields. */
    private object Reference {
        private val attribute = Regex("([A-Za-z0-9_-]+)=\"([^\"]*)\"")
        private val onDemand = Regex("/(movie|series)/|\\.(mp4|mkv|avi|mov)(\\?|$)", RegexOption.IGNORE_CASE)

        fun read(
            info: String,
            url: String,
        ): List<Any?>? {
            if (onDemand.containsMatchIn(url)) return null
            val attributes =
                attribute.findAll(info).associate { it.groupValues[1].lowercase() to it.groupValues[2].trim() }
            val title = info.replace(attribute, "").substringAfter(',', "").trim()
            val name = title.ifEmpty { attributes["tvg-name"].orEmpty() }
            if (name.isEmpty() || name.startsWith("##") || name.endsWith("##")) return null
            val groups =
                attributes["group-title"]
                    .orEmpty()
                    .split(';')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .ifEmpty { listOf("") }
            return listOf(
                name,
                groups,
                attributes["tvg-id"]?.ifEmpty { null },
                attributes["tvg-logo"]?.takeIf { it.startsWith("http") },
                attributes["http-user-agent"]?.ifEmpty { null },
                attributes["http-referrer"]?.ifEmpty { null },
            )
        }
    }
}
