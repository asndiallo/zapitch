package app.zapitch.domain.catalog

/** Separates a channel's name from the quality written into it. */
public object QualityParser {
    public data class Result(
        /** The name without quality, for display. */
        val title: String,
        /** Comparable form of [title]. */
        val stem: String,
        /** Such as "FHD RAW", or empty when the name states no quality. */
        val label: String,
        /** Higher is better. */
        val rank: Int,
    )

    private const val WORDS =
        "8K|4K|UHD|QHD|FHD|HD|HQ|LQ|SD|HEVC|H\\.?26[45]|RAW|(?:2160|1440|1080|840|720|576|540|480|360|240)[PI]|" +
            "(?:25|30|50|60)FPS"
    private val quality = Regex("(?<![\\w+])(?:$WORDS)(?![\\w+])", RegexOption.IGNORE_CASE)
    private val emptyBrackets = Regex("[(\\[]\\s*[/|-]*\\s*[)\\]]")
    private val spaces = Regex("\\s+")
    private val edges = charArrayOf(' ', '-', '|', ':', '/')

    private val resolutionRank =
        mapOf(
            "4K" to 60,
            "UHD" to 60,
            "2160P" to 60,
            "QHD" to 55,
            "1440P" to 55,
            "FHD" to 50,
            "1080P" to 50,
            "1080I" to 49,
            "HD" to 40,
            "720P" to 40,
            "HQ" to 40,
            "840P" to 40,
            // Usually an upscale with a label TVs can't honor, so never the automatic choice over HD.
            "8K" to 35,
            "SD" to 20,
            "576P" to 20,
            "576I" to 20,
            "540P" to 20,
            "480P" to 18,
            "480I" to 18,
            "360P" to 10,
            "LQ" to 10,
            "240P" to 5,
        )
    private const val UNSTATED_RANK = 30

    public fun parse(name: String): Result {
        val plain = Superscripts.toPlain(name)
        val found =
            quality
                .findAll(plain)
                .map { it.value.uppercase() }
                .distinct()
                .toList()
        val title =
            plain
                .replace(quality, " ")
                .replace(emptyBrackets, " ")
                .replace(spaces, " ")
                .trim(*edges)
        val best = found.mapNotNull { resolutionRank[it] }.maxOrNull() ?: UNSTATED_RANK
        // Among equals, the plain version is the safest to play.
        val rank = best * 10 - found.count { it !in resolutionRank }
        return Result(title, stemOf(title), found.joinToString(" "), rank)
    }

    private fun stemOf(title: String): String =
        title
            .uppercase()
            .replace('/', ' ')
            .replace(spaces, " ")
            .trim()
}
