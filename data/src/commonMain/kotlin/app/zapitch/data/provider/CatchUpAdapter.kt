package app.zapitch.data.provider

import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.StreamFormat
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.model.StreamSpec

/** Recordings of one kind of provider. */
internal interface CatchUpAdapter<A : ProviderAccount> {
    /** Null if the provider doesn't list them, so the guide says what there is. */
    suspend fun recordings(
        account: A,
        stream: StreamSpec,
    ): List<Programme>?

    suspend fun locate(
        account: A,
        stream: StreamSpec,
        programme: Programme,
        format: StreamFormat,
        nowMillis: Long,
    ): StreamLocation
}
