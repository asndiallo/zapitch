package app.zapitch.core

import app.cash.sqldelight.db.SqlDriver
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.GuideAddresses
import app.zapitch.domain.port.PinHasher
import app.zapitch.domain.port.PlaybackSettingsStore
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher

/** What each platform makes its own way, for [Core] to build the rest on. */
public class Platform(
    /** The app's database, opened with this platform's driver. */
    public val database: SqlDriver,
    /** With this platform's engine and timeouts. */
    public val http: HttpClient,
    /** Where logins are kept, encrypted by the system. */
    public val vault: AccountVault,
    public val guideAddresses: GuideAddresses,
    /** Where the devices this one is paired with are kept, with their keys. */
    public val pairedDevices: SecretText,
    public val playbackSettings: PlaybackSettingsStore,
    public val pinHasher: PinHasher,
    /** Where reading and writing waits: disk and network. */
    public val io: CoroutineDispatcher,
    public val clock: Clock,
)
