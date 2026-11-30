package app.zapitch.data.portal

import app.zapitch.data.http.ProviderHttp
import app.zapitch.data.http.firstReachable
import app.zapitch.data.provider.CategoryGrouper
import app.zapitch.data.provider.ChannelNames
import app.zapitch.data.provider.GuideAdapter
import app.zapitch.data.provider.ProviderAdapter
import app.zapitch.data.provider.providerJson
import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogChannel
import app.zapitch.domain.model.CatalogProgramme
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.ProviderAccount.Portal
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.StreamFormat
import app.zapitch.domain.model.StreamHeaders
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.model.StreamSpec
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.io.decodeFromSource

/** Stalker portals identify a box by MAC address, then issue a token that can expire at any time. */
@OptIn(ExperimentalSerializationApi::class)
internal class PortalAdapter(
    private val http: ProviderHttp,
) : ProviderAdapter<Portal> {
    val guide: GuideAdapter<Portal> =
        GuideAdapter { account, onBatch ->
            val channels = call<GuideDto>(account, "itv", "get_epg_info", "period" to GUIDE_HOURS).data
            channels.forEach { (channel, programmes) -> onBatch(programmes.mapNotNull { it.toProgramme(channel) }) }
        }

    private class Session(
        val account: Portal,
        val token: String,
    )

    private val sessionLock = Mutex()
    private var session: Session? = null

    override suspend fun authenticate(account: Portal): Portal {
        val mac = PortalAddress.normalizeMac(account.mac)
        return firstReachable(PortalAddress.endpoints(account.url)) { endpoint ->
            Portal(endpoint, mac).also { openSession(it) }
        }
    }

    override suspend fun load(
        account: Portal,
        onBatch: (List<CatalogChannel>) -> Unit,
    ): List<CatalogCategory> {
        val channels = call<ChannelsDto>(account, "itv", "get_all_channels").data.mapNotNull { it.toChannel() }
        if (channels.isEmpty()) throw ProviderException.UnexpectedResponse()
        onBatch(channels)
        return call<List<GenreDto>>(account, "itv", "get_genres")
            .filter { it.id.isNotEmpty() && it.id != ALL_GENRES }
            .map { CatalogCategory(it.id, it.title.trim(), CategoryGrouper.groupOf(it.title)) }
    }

    override suspend fun locate(
        account: Portal,
        stream: StreamSpec,
        format: StreamFormat,
    ): StreamLocation {
        val link = call<LinkDto>(account, "itv", "create_link", "cmd" to stream.ref)
        // Links may be prefixed with the box's player, as in "ffmpeg http://…".
        val url = link.cmd.trim().substringAfterLast(' ')
        if (!url.startsWith("http")) throw ProviderException.UnexpectedResponse()
        return StreamLocation(url, StreamHeaders(userAgent = USER_AGENT))
    }

    /** Repeats once with a new session, because an expired token looks like an unreadable response. */
    private suspend inline fun <reified T> call(
        account: Portal,
        type: String,
        action: String,
        vararg parameters: Pair<String, String>,
    ): T =
        try {
            send(account, currentSession(account).token, type, action, *parameters)
        } catch (e: ProviderException) {
            if (e is ProviderException.Unreachable) throw e
            send(account, openSession(account).token, type, action, *parameters)
        }

    private suspend fun currentSession(account: Portal): Session =
        session?.takeIf { it.account == account } ?: openSession(account)

    private suspend fun openSession(account: Portal): Session =
        sessionLock.withLock {
            val token = send<TokenDto>(account, token = null, "stb", "handshake").token
            if (token.isEmpty()) throw ProviderException.InvalidLogin()
            val profile = send<ProfileDto>(account, token, "stb", "get_profile")
            if (profile.id.isEmpty() || profile.id == "0") throw ProviderException.InvalidLogin()
            if (profile.blocked == "1") throw ProviderException.Inactive()
            Session(account, token).also { session = it }
        }

    private suspend inline fun <reified T> send(
        account: Portal,
        token: String?,
        type: String,
        action: String,
        vararg parameters: Pair<String, String>,
    ): T =
        http.get(
            url = account.url,
            configure = {
                parameter("type", type)
                parameter("action", action)
                parameters.forEach { (name, value) -> parameter(name, value) }
                parameter("JsHttpRequest", "1-xml")
                header("Cookie", "mac=${account.mac}; stb_lang=en; timezone=UTC")
                header("User-Agent", USER_AGENT)
                header("X-User-Agent", "Model: MAG250; Link: WiFi")
                token?.let { header("Authorization", "Bearer $it") }
            },
            read = { providerJson.decodeFromSource<Envelope<T>>(it).js },
        )

    private fun ChannelDto.toChannel(): CatalogChannel? {
        val channelId = id.toLongOrNull() ?: return null
        val title = name.trim()
        if (!ChannelNames.isUsable(title) || cmd.isBlank()) return null
        return CatalogChannel(
            id = channelId,
            categoryIds = listOf(genreId),
            name = title,
            logoUrl = logo.takeIf { it.startsWith("http") },
            // A portal lists its guide by channel.
            guideId = id,
            stream = StreamSpec(cmd),
        )
    }

    private fun ProgrammeDto.toProgramme(channel: String): CatalogProgramme? {
        val start = start.toLongOrNull() ?: return null
        val end = end.toLongOrNull() ?: return null
        val description = description.trim().ifEmpty { null }
        return CatalogProgramme(
            channel,
            Programme(title.trim(), description, start * SECOND_MILLIS, end * SECOND_MILLIS),
        )
    }

    private companion object {
        const val GUIDE_HOURS = "48"
        const val SECOND_MILLIS = 1_000L
        const val ALL_GENRES = "*"

        /** Portals only answer to set-top boxes. */
        const val USER_AGENT =
            "Mozilla/5.0 (QtEmbedded; U; Linux; C) AppleWebKit/533.3 (KHTML, like Gecko) " +
                "MAG200 stbapp ver: 2 rev: 250 Safari/533.3"
    }
}
