package app.zapitch.data.m3u

import app.zapitch.data.http.ProviderHttp
import app.zapitch.data.http.UrlCandidates
import app.zapitch.data.http.firstReachable
import app.zapitch.data.provider.CatchUpAdapter
import app.zapitch.data.provider.CategoryGrouper
import app.zapitch.data.provider.GuideAdapter
import app.zapitch.data.provider.ProviderAdapter
import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogChannel
import app.zapitch.domain.model.ProviderAccount.M3u
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.StreamFormat
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.model.StreamSpec
import io.ktor.http.URLBuilder
import io.ktor.http.takeFrom
import kotlinx.io.Source
import kotlinx.io.readLine

internal class M3uAdapter(
    private val http: ProviderHttp,
) : ProviderAdapter<M3u> {
    val guide: GuideAdapter<M3u> = M3uGuide(http)
    val catchUp: CatchUpAdapter<M3u> = M3uCatchUp()

    override suspend fun authenticate(account: M3u): M3u =
        firstReachable(UrlCandidates.of(account.url)) { url ->
            val hasChannels = http.get(url) { source -> M3uParser.parse(source.lines()).any() }
            if (!hasChannels) throw ProviderException.UnexpectedResponse()
            M3u(url)
        }

    override suspend fun load(
        account: M3u,
        onBatch: (List<CatalogChannel>) -> Unit,
    ): List<CatalogCategory> {
        val groups = LinkedHashSet<String>()
        val ids = StableIds()
        http.get(account.url) { source ->
            M3uParser
                .parse(source.lines())
                .onEach { groups += it.groups }
                .map { it.toChannel(ids.idOf(it), account.url) }
                .chunked(BATCH_SIZE)
                .forEach(onBatch)
        }
        if (groups.isEmpty()) throw ProviderException.UnexpectedResponse()
        return groups.map { CatalogCategory(it, it.ifEmpty { UNGROUPED }, CategoryGrouper.groupOfPlaylistGroup(it)) }
    }

    override suspend fun locate(
        account: M3u,
        stream: StreamSpec,
        format: StreamFormat,
    ): StreamLocation = StreamLocation(stream.ref, stream.headers)

    private fun Source.lines(): Sequence<String> = generateSequence { readLine() }

    private fun M3uEntry.toChannel(
        id: Long,
        playlistUrl: String,
    ): CatalogChannel {
        val live = resolve(playlistUrl, url)
        val tags = catchUp
        val template = tags?.let { CatchUpTemplate.of(it, live) }
        return CatalogChannel(
            id = id,
            categoryIds = groups,
            name = name,
            logoUrl = logoUrl,
            guideId = guideId,
            archiveDays = if (tags != null && template != null) tags.days else 0,
            stream = StreamSpec(live, headers, template),
        )
    }

    private fun resolve(
        playlistUrl: String,
        url: String,
    ): String = if ("://" in url) url else URLBuilder(playlistUrl.substringBefore('?')).takeFrom(url).buildString()

    private companion object {
        const val BATCH_SIZE = 500
        const val UNGROUPED = "Other"
    }
}
