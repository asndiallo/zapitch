package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.AccountVault
import kotlinx.coroutines.CoroutineDispatcher

/** [vault], noting when a login changes, which the database can't see. The note never holds the login. */
public class NotedAccountVault(
    private val vault: AccountVault,
    private val db: ZapitchDatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : AccountVault by vault {
    override suspend fun save(
        source: SourceId,
        account: ProviderAccount,
    ) {
        vault.save(source, account)
        db.noteSource(source, ChangeKinds.LOGIN, ioDispatcher)
    }
}
