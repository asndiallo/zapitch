package app.zapitch.domain.usecase

import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.model.guideKey
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.CatchUpSource
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.PlaybackSettingsStore
import app.zapitch.domain.port.ProgrammeReader
import app.zapitch.domain.port.RecordingAddresses

/** Programmes that are over but can still be watched. */
public class CatchUp(
    private val provider: CatchUpSource,
    private val guide: ProgrammeReader,
    private val addresses: RecordingAddresses,
    private val vault: AccountVault,
    private val settings: PlaybackSettingsStore,
    private val clock: Clock,
) {
    /** Newest first. */
    public suspend fun recordings(channel: Channel): List<Programme> {
        val now = clock.epochMillis()
        val oldest = now - channel.archiveDays * DAY_MILLIS
        return (provider.recordings(account(channel), channel.stream) ?: fromGuide(channel, oldest, now))
            .filter { it.title.isNotBlank() && it.endMillis > it.startMillis }
            .filter { it.startMillis >= oldest && it.endMillis <= now }
            .distinctBy { it.startMillis }
            .sortedByDescending { it.startMillis }
    }

    /** With some time after the listed end, since live events often run over. */
    public suspend fun locate(
        channel: Channel,
        programme: Programme,
    ): StreamLocation {
        val now = clock.epochMillis()
        val end = minOf(programme.endMillis + OVERRUN_MILLIS, now)
        val extended = programme.copy(endMillis = maxOf(end, programme.endMillis))
        val stream = channel.stream.copy(catchUp = addresses.of(channel.key))
        return provider.locate(account(channel), stream, extended, settings.settings.value.format, now)
    }

    private suspend fun fromGuide(
        channel: Channel,
        fromMillis: Long,
        toMillis: Long,
    ): List<Programme> {
        val key = channel.guideKey ?: return emptyList()
        return guide.programmes(setOf(key), fromMillis, toMillis)[key].orEmpty()
    }

    private suspend fun account(channel: Channel): ProviderAccount =
        vault.load(channel.key.source) ?: throw ProviderException.InvalidLogin()

    private companion object {
        const val DAY_MILLIS = 24L * 60 * 60 * 1000
        const val OVERRUN_MILLIS = 10L * 60 * 1000
    }
}
