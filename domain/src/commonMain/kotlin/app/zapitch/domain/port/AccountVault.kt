package app.zapitch.domain.port

import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.SourceId

/** Keeps logins encrypted on this device. */
public interface AccountVault {
    /** Null when the login is missing or can no longer be read. */
    public suspend fun load(source: SourceId): ProviderAccount?

    public suspend fun save(
        source: SourceId,
        account: ProviderAccount,
    )

    public suspend fun remove(source: SourceId)
}
