package app.zapitch.data.provider

import app.zapitch.data.guide.xmltv
import app.zapitch.data.http.ProviderHttp
import app.zapitch.data.m3u.M3uAdapter
import app.zapitch.data.portal.PortalAdapter
import app.zapitch.data.xtream.XtreamAdapter
import app.zapitch.data.xtream.XtreamLink
import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogChannel
import app.zapitch.domain.model.CatalogProgramme
import app.zapitch.domain.model.CatalogTitle
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.StreamFormat
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.model.StreamSpec
import app.zapitch.domain.model.TitleDetails
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.CatalogSource
import app.zapitch.domain.port.CatchUpSource
import app.zapitch.domain.port.GuideSource
import app.zapitch.domain.port.OnDemandSource
import app.zapitch.domain.port.StreamLocator
import app.zapitch.domain.port.XmltvSource
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher

/** Sends each account to the adapter for its kind. */
public class Providers(
    client: HttpClient,
    ioDispatcher: CoroutineDispatcher,
) : CatalogSource,
    StreamLocator,
    OnDemandSource,
    GuideSource,
    XmltvSource,
    CatchUpSource {
    private val http = ProviderHttp(client, ioDispatcher)
    private val xtream = XtreamAdapter(http)
    private val m3u = M3uAdapter(http)
    private val portal = PortalAdapter(http)

    override suspend fun authenticate(account: ProviderAccount): ProviderAccount =
        when (account) {
            is ProviderAccount.Xtream -> xtream.authenticate(account)
            is ProviderAccount.M3u -> authenticateAsXtream(account) ?: m3u.authenticate(account)
            is ProviderAccount.Portal -> portal.authenticate(account)
        }

    override suspend fun relocate(
        account: ProviderAccount,
        address: String,
    ): ProviderAccount =
        when (account) {
            is ProviderAccount.Xtream -> xtream.authenticate(account.copy(baseUrl = address))
            is ProviderAccount.M3u -> m3u.authenticate(account.copy(url = address))
            is ProviderAccount.Portal -> portal.authenticate(account.copy(url = address))
        }

    override suspend fun load(
        account: ProviderAccount,
        onBatch: (List<CatalogChannel>) -> Unit,
    ): List<CatalogCategory> =
        when (account) {
            is ProviderAccount.Xtream -> xtream.load(account, onBatch)
            is ProviderAccount.M3u -> m3u.load(account, onBatch)
            is ProviderAccount.Portal -> portal.load(account, onBatch)
        }

    override suspend fun locate(
        account: ProviderAccount,
        stream: StreamSpec,
        format: StreamFormat,
    ): StreamLocation =
        when (account) {
            is ProviderAccount.Xtream -> xtream.locate(account, stream, format)
            is ProviderAccount.M3u -> m3u.locate(account, stream, format)
            is ProviderAccount.Portal -> portal.locate(account, stream, format)
        }

    override suspend fun guide(
        account: ProviderAccount,
        onBatch: (List<CatalogProgramme>) -> Unit,
    ): Unit =
        when (account) {
            is ProviderAccount.Xtream -> xtream.guide.load(account, onBatch)
            is ProviderAccount.M3u -> m3u.guide.load(account, onBatch)
            is ProviderAccount.Portal -> portal.guide.load(account, onBatch)
        }

    override suspend fun guide(
        address: String,
        onBatch: (List<CatalogProgramme>) -> Unit,
    ): Unit = http.xmltv(address, onBatch = onBatch)

    override suspend fun recordings(
        account: ProviderAccount,
        stream: StreamSpec,
    ): List<Programme>? =
        when (account) {
            is ProviderAccount.Xtream -> xtream.catchUp.recordings(account, stream)
            is ProviderAccount.M3u -> m3u.catchUp.recordings(account, stream)
            is ProviderAccount.Portal -> emptyList()
        }

    override suspend fun locate(
        account: ProviderAccount,
        stream: StreamSpec,
        programme: Programme,
        format: StreamFormat,
        nowMillis: Long,
    ): StreamLocation =
        when (account) {
            is ProviderAccount.Xtream -> xtream.catchUp.locate(account, stream, programme, format, nowMillis)
            is ProviderAccount.M3u -> m3u.catchUp.locate(account, stream, programme, format, nowMillis)
            is ProviderAccount.Portal -> throw ProviderException.UnexpectedResponse()
        }

    override suspend fun titleCategories(
        account: ProviderAccount,
        kind: TitleKind,
    ): List<CatalogCategory> =
        when (account) {
            is ProviderAccount.Xtream -> xtream.onDemand.categories(account, kind)
            is ProviderAccount.M3u, is ProviderAccount.Portal -> emptyList()
        }

    override suspend fun titles(
        account: ProviderAccount,
        kind: TitleKind,
        categoryId: String?,
        onBatch: (List<CatalogTitle>) -> Unit,
    ): Unit =
        when (account) {
            is ProviderAccount.Xtream -> xtream.onDemand.titles(account, kind, categoryId, onBatch)
            is ProviderAccount.M3u, is ProviderAccount.Portal -> Unit
        }

    override suspend fun details(
        account: ProviderAccount,
        kind: TitleKind,
        id: Long,
    ): TitleDetails =
        when (account) {
            is ProviderAccount.Xtream -> xtream.onDemand.details(account, kind, id)
            is ProviderAccount.M3u, is ProviderAccount.Portal -> throw ProviderException.UnexpectedResponse()
        }

    override suspend fun locate(
        account: ProviderAccount,
        kind: TitleKind,
        id: Long,
        extension: String,
    ): StreamLocation =
        when (account) {
            is ProviderAccount.Xtream -> xtream.onDemand.locate(account, kind, id, extension)
            is ProviderAccount.M3u, is ProviderAccount.Portal -> throw ProviderException.UnexpectedResponse()
        }

    /** Many M3U links come from Xtream servers, which offer more than the playlist does. */
    private suspend fun authenticateAsXtream(account: ProviderAccount.M3u): ProviderAccount? =
        try {
            XtreamLink.parse(account.url)?.let { xtream.authenticate(it) }
        } catch (_: ProviderException) {
            null
        }
}
