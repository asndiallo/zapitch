package app.zapitch.domain.usecase

import app.zapitch.domain.model.PinCheck
import app.zapitch.domain.model.PinTries
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.PinHasher
import app.zapitch.domain.port.PinStore
import kotlin.experimental.or
import kotlin.experimental.xor

/**
 * A four-digit PIN can't resist someone who has the database, only someone at the remote. What protects it is the
 * wait after wrong tries, which grows each time.
 */
public class CheckPin(
    private val store: PinStore,
    private val hasher: PinHasher,
    private val clock: Clock,
) {
    /** When the next try is allowed, if it isn't now. */
    public suspend fun blockedUntil(profile: ProfileId): Long? {
        val now = clock.epochMillis()
        return store
            .tries(profile)
            .blockedUntilMillis
            .takeIf { it > now }
            ?.let { capped(it, now) }
    }

    public suspend operator fun invoke(
        profile: ProfileId,
        digits: String,
    ): PinCheck {
        val pin = store.pin(profile) ?: return PinCheck.Correct
        val now = clock.epochMillis()
        val tries = store.tries(profile)
        if (tries.blockedUntilMillis > now) return PinCheck.Blocked(capped(tries.blockedUntilMillis, now))
        if (sameBytes(hasher.hash(digits, pin.salt), pin.hash)) {
            if (tries != PinTries()) store.setTries(profile, PinTries())
            return PinCheck.Correct
        }
        val failures = tries.failures + 1
        val wait = waitAfter(failures)
        store.setTries(profile, PinTries(failures, if (wait > 0) now + wait else 0))
        return if (wait > 0) PinCheck.Blocked(now + wait) else PinCheck.Wrong(FREE_TRIES - failures)
    }

    /** A clock set back must not turn a short wait into a long one. */
    private fun capped(
        until: Long,
        now: Long,
    ) = minOf(until, now + WAITS.last())

    public companion object {
        /** Wrong PINs allowed before the first wait. */
        public const val FREE_TRIES: Int = 5

        /** After the free tries, each wrong PIN waits for the next of these, then the last again. */
        public val WAITS: List<Long> = listOf(30_000L, 60_000L, 5 * 60_000L, 15 * 60_000L, 60 * 60_000L)

        public fun waitAfter(failures: Int): Long =
            if (failures < FREE_TRIES) 0 else WAITS[minOf(failures - FREE_TRIES, WAITS.lastIndex)]

        /** Takes as long whatever the bytes, so timing doesn't tell how much of a hash matched. */
        internal fun sameBytes(
            a: ByteArray,
            b: ByteArray,
        ): Boolean {
            if (a.size != b.size) return false
            var difference: Byte = 0
            for (i in a.indices) difference = difference or (a[i] xor b[i])
            return difference == 0.toByte()
        }
    }
}
