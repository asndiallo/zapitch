package app.zapitch.data.xtream

import app.zapitch.data.http.ProviderHttp
import app.zapitch.data.http.firstReachable
import app.zapitch.data.provider.CatchUpAdapter
import app.zapitch.data.provider.ChannelNames
import app.zapitch.data.provider.GuideAdapter
import app.zapitch.data.provider.OnDemandAdapter
import app.zapitch.data.provider.ProviderAdapter
import app.zapitch.data.provider.providerJson
import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogChannel
import app.zapitch.domain.model.ProviderAccount.Xtream
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.StreamFormat
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.model.StreamSpec
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.io.decodeFromSource
import kotlinx.serialization.json.io.decodeSourceToSequence

@OptIn(ExperimentalSerializationApi::class)
internal class XtreamAdapter(
    http: ProviderHttp,
) : ProviderAdapter<Xtream> {
    private val api = XtreamApi(http)
    val catchUp: CatchUpAdapter<Xtream> = XtreamCatchUp(api)
    val guide: GuideAdapter<Xtream> = XtreamGuide(http)
    val onDemand: OnDemandAdapter<Xtream> = XtreamOnDemand(api)

    override suspend fun authenticate(account: Xtream): Xtream =
        firstReachable(ServerAddress.candidates(account.baseUrl)) { baseUrl ->
            account.copy(baseUrl = baseUrl).also { verifyLogin(it) }
        }

    override suspend fun load(
        account: Xtream,
        onBatch: (List<CatalogChannel>) -> Unit,
    ): List<CatalogCategory> {
        api.request(account, "get_live_streams") { source ->
            providerJson
                .decodeSourceToSequence<ChannelDto>(source, DecodeSequenceMode.ARRAY_WRAPPED)
                .mapNotNull { it.toChannel() }
                .chunked(BATCH_SIZE)
                .forEach(onBatch)
        }
        return api.request(account, "get_live_categories") { it.readCategories() }
    }

    override suspend fun locate(
        account: Xtream,
        stream: StreamSpec,
        format: StreamFormat,
    ): StreamLocation = StreamLocation(api.streamUrl(account, "live", "${stream.ref}.${format.extension}"))

    private suspend fun verifyLogin(account: Xtream) {
        val login = api.request(account, action = null) { providerJson.decodeFromSource<LoginDto>(it) }
        val user = login.user ?: throw ProviderException.UnexpectedResponse()
        if (user.auth != "1" && user.auth != "true") throw ProviderException.InvalidLogin()
        val active = user.status.isEmpty() || user.status.equals("Active", ignoreCase = true)
        if (!active) throw ProviderException.Inactive()
    }

    private fun ChannelDto.toChannel(): CatalogChannel? {
        val channelId = id.toLongOrNull() ?: return null
        val title = name.trim()
        if (!ChannelNames.isUsable(title)) return null
        return CatalogChannel(
            id = channelId,
            categoryIds = listOf(categoryId),
            name = title,
            logoUrl = logo.takeIf { it.startsWith("http") },
            guideId = guideId.takeIf(String::isNotEmpty),
            archiveDays = if (archive == "1") archiveDays.toIntOrNull() ?: 0 else 0,
            stream = StreamSpec(id),
        )
    }

    private companion object {
        const val BATCH_SIZE = 500
    }
}
