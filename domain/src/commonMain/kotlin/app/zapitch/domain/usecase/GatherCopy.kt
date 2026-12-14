package app.zapitch.domain.usecase

import app.zapitch.domain.model.CopiedSource
import app.zapitch.domain.model.DeviceCopy
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.GuideAddresses
import app.zapitch.domain.port.PlaybackSettingsStore
import app.zapitch.domain.port.ProfileCopies
import app.zapitch.domain.port.SharedSources
import app.zapitch.domain.port.SourceStore
import kotlinx.coroutines.flow.first

/** Gathers this device's logins and profiles, for another device to use. */
public class GatherCopy(
    private val sources: SourceStore,
    private val vault: AccountVault,
    private val guides: GuideAddresses,
    private val profiles: ProfileCopies,
    private val settings: PlaybackSettingsStore,
    private val shared: SharedSources,
) {
    /** A source whose login can't be read is left out: the other device couldn't use it. */
    public suspend operator fun invoke(): DeviceCopy {
        val names = shared.names()
        val leftOut = mutableListOf<String>()
        return DeviceCopy(
            sources =
                sources.sources().first().mapNotNull { source ->
                    val account = vault.load(source.id)
                    if (account == null) leftOut += source.name
                    account?.let {
                        CopiedSource(
                            source.id,
                            source.name,
                            it,
                            guides.of(source.id),
                            names[source.id]?.id,
                        )
                    }
                },
            profiles = profiles.read(),
            preferences = settings.settings.value.taste(),
            leftOut = leftOut,
        )
    }
}
