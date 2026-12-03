package app.zapitch.data.m3u

import app.zapitch.data.provider.CatchUpAdapter
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.ProviderAccount.M3u
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.StreamFormat
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.model.StreamSpec

/** A playlist doesn't list recordings, so they come from the guide; their addresses, from each channel's template. */
internal class M3uCatchUp : CatchUpAdapter<M3u> {
    override suspend fun recordings(
        account: M3u,
        stream: StreamSpec,
    ): List<Programme>? = null

    override suspend fun locate(
        account: M3u,
        stream: StreamSpec,
        programme: Programme,
        format: StreamFormat,
        nowMillis: Long,
    ): StreamLocation {
        val template = stream.catchUp ?: throw ProviderException.UnexpectedResponse()
        val url = CatchUpTemplate.expand(template, programme.startMillis, programme.endMillis, nowMillis)
        return StreamLocation(url, stream.headers)
    }
}
