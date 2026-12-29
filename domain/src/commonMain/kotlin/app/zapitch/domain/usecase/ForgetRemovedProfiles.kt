package app.zapitch.domain.usecase

import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.RemovedProfiles

/** A removed profile can be brought back for 30 days, then nothing of it is kept. */
public class ForgetRemovedProfiles(
    private val removed: RemovedProfiles,
    private val clock: Clock,
) {
    public suspend operator fun invoke(): Unit = removed.forgetBefore(clock.epochMillis() - KEPT_DAYS * MILLIS_PER_DAY)

    public companion object {
        public const val KEPT_DAYS: Int = 30
        private const val MILLIS_PER_DAY = 86_400_000L

        /** The day that has begun counts. */
        public fun daysLeft(
            removedAtMillis: Long,
            nowMillis: Long,
        ): Int {
            val left = removedAtMillis + KEPT_DAYS * MILLIS_PER_DAY - nowMillis
            // A clock set back must not keep one for longer.
            return ((left + MILLIS_PER_DAY - 1) / MILLIS_PER_DAY).coerceIn(0, KEPT_DAYS.toLong()).toInt()
        }
    }
}
