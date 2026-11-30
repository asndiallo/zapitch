package app.zapitch.domain.port

import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.StreamFormat
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.model.StreamSpec
import kotlin.coroutines.cancellation.CancellationException

public fun interface StreamLocator {
    /** Ask again for each start, because a location can expire. */
    @Throws(ProviderException::class, CancellationException::class)
    public suspend fun locate(
        account: ProviderAccount,
        stream: StreamSpec,
        format: StreamFormat,
    ): StreamLocation
}
