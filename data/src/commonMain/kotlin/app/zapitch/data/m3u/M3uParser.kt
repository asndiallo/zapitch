package app.zapitch.data.m3u

import app.zapitch.data.provider.ChannelNames
import app.zapitch.domain.model.StreamHeaders

internal data class M3uEntry(
    val name: String,
    val groups: List<String>,
    val guideId: String?,
    val logoUrl: String?,
    val url: String,
    val headers: StreamHeaders,
    val catchUp: M3uCatchUpTags? = null,
)

/** Reads a playlist line by line, so its size doesn't matter. */
internal object M3uParser {
    private val onDemandFolders = listOf("/movie/", "/series/")
    private val onDemandFiles = listOf(".mp4", ".mkv", ".avi", ".mov")
    private const val HEADER = "#EXTM3U"
    private const val INFO = "#EXTINF:"
    private const val GROUP = "#EXTGRP:"
    private const val OPTION = "#EXTVLCOPT:"
    private const val BYTE_ORDER_MARK = '\uFEFF'

    /** Live entries only. An HLS stream is also M3U, but it isn't a list of channels, so it yields none. */
    fun parse(lines: Sequence<String>): Sequence<M3uEntry> =
        sequence {
            var playlistTags = emptyMap<String, String>()
            var info: String? = null
            var group: String? = null
            var options = emptyMap<String, String>()
            for (raw in lines) {
                val line = raw.trim().trimStart(BYTE_ORDER_MARK)
                when {
                    line.startsWith("#EXT-X-TARGETDURATION") || line.startsWith("#EXT-X-STREAM-INF") -> {
                        return@sequence
                    }

                    line.startsWith(HEADER) -> {
                        playlistTags = M3uAttributes.of(line.removePrefix(HEADER)).values
                    }

                    line.startsWith(INFO) -> {
                        info = line.removePrefix(INFO)
                    }

                    line.startsWith(GROUP) -> {
                        group = line.removePrefix(GROUP).trim()
                    }

                    line.startsWith(OPTION) -> {
                        val option = line.removePrefix(OPTION)
                        val name = option.substringBefore('=').trim().lowercase()
                        options = options + (name to option.substringAfter('=', "").trim())
                    }

                    line.isNotEmpty() && !line.startsWith("#") -> {
                        info?.let { entry(it, group, options, playlistTags, line) }?.let { yield(it) }
                        info = null
                        group = null
                        options = emptyMap()
                    }
                }
            }
        }

    private fun entry(
        info: String,
        extGroup: String?,
        options: Map<String, String>,
        playlistTags: Map<String, String>,
        url: String,
    ): M3uEntry? {
        if (isOnDemand(url)) return null
        val parsed = M3uAttributes.of(info)
        val attributes = parsed.values
        // Attribute values may contain commas, so the name is found after removing them.
        val title = parsed.rest.substringAfter(',', "").trim()
        val name = title.ifEmpty { attributes["tvg-name"].orEmpty() }
        if (!ChannelNames.isUsable(name)) return null
        return M3uEntry(
            name = name,
            groups = groups(attributes["group-title"].orEmpty().ifEmpty { extGroup.orEmpty() }),
            guideId = attributes["tvg-id"]?.ifEmpty { null },
            logoUrl = attributes["tvg-logo"]?.takeIf { it.startsWith("http") },
            url = url,
            headers =
                StreamHeaders(
                    userAgent = header("http-user-agent", options, attributes),
                    referrer = header("http-referrer", options, attributes),
                ),
            catchUp = M3uCatchUpTags.of(attributes, playlistTags),
        )
    }

    /** Films and episodes are listed with the channels in some playlists. */
    private fun isOnDemand(url: String): Boolean =
        onDemandFolders.any { url.contains(it, ignoreCase = true) } ||
            onDemandFiles.any { endsFile(url, it) }

    /** [extension] at the end of [url], or just before its query. */
    private fun endsFile(
        url: String,
        extension: String,
    ): Boolean {
        var at = url.indexOf(extension, ignoreCase = true)
        while (at >= 0) {
            val after = at + extension.length
            if (after == url.length || url[after] == '?') return true
            at = url.indexOf(extension, after, ignoreCase = true)
        }
        return false
    }

    private fun header(
        name: String,
        options: Map<String, String>,
        attributes: Map<String, String>,
    ): String? = (options[name] ?: attributes[name])?.ifEmpty { null }

    /** A channel can be in several groups, separated by semicolons. */
    private fun groups(text: String): List<String> =
        text
            .split(';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .ifEmpty { listOf("") }
}
