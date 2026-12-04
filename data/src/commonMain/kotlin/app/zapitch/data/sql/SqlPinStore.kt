package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.HashedPin
import app.zapitch.domain.model.PinTries
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.port.PinStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

public class SqlPinStore(
    db: ZapitchDatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : PinStore {
    private val queries = db.profileQueries

    override suspend fun pin(profile: ProfileId): HashedPin? =
        withContext(ioDispatcher) {
            val row = queries.pin(profile.value).executeAsOneOrNull() ?: return@withContext null
            val hash = row.pinHash ?: return@withContext null
            val salt = row.pinSalt ?: return@withContext null
            HashedPin(hash, salt)
        }

    override suspend fun setLock(
        profile: ProfileId,
        pin: HashedPin?,
        kids: Boolean,
    ): Unit =
        withContext(ioDispatcher) {
            queries.setLock(pinHash = pin?.hash, pinSalt = pin?.salt, kids = if (kids) 1 else 0, id = profile.value)
        }

    override suspend fun tries(profile: ProfileId): PinTries =
        withContext(ioDispatcher) {
            queries
                .pinTries(profile.value)
                .executeAsOneOrNull()
                ?.let { PinTries(it.pinFailures.toInt(), it.pinBlockedUntil) }
                ?: PinTries()
        }

    override suspend fun setTries(
        profile: ProfileId,
        tries: PinTries,
    ): Unit =
        withContext(ioDispatcher) {
            queries.setPinTries(tries.failures.toLong(), tries.blockedUntilMillis, profile.value)
        }
}
