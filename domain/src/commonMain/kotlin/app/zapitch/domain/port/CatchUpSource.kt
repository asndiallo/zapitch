package app.zapitch.domain.port

import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.StreamFormat
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.model.StreamSpec
import kotlin.coroutines.cancellation.CancellationException

/** What providers record of their channels. */
public interface CatchUpSource {
    /** What can be watched again, in no particular order, or null if the provider doesn't list it: then the guide does. */
    @Throws(ProviderException::class, CancellationException::class)
    public suspend fun recordings(
        account: ProviderAccount,
        stream: StreamSpec,
    ): List<Programme>?

    /** Ask again for each start, because a location can expire. */
    @Throws(ProviderException::class, CancellationException::class)
    public suspend fun locate(
        account: ProviderAccount,
        stream: StreamSpec,
        programme: Programme,
        format: StreamFormat,
        nowMillis: Long,
    ): StreamLocation
}
