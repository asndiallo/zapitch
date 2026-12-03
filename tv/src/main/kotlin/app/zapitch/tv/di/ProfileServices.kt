package app.zapitch.tv.di

import app.zapitch.domain.model.Fixture
import app.zapitch.domain.port.CatalogReader
import app.zapitch.domain.port.FollowStore
import app.zapitch.domain.port.GroupSelection
import app.zapitch.domain.port.GuideReader
import app.zapitch.domain.port.ReminderStore
import app.zapitch.domain.port.TitleReader
import app.zapitch.domain.port.UserLibrary
import app.zapitch.domain.port.WatchStore
import app.zapitch.domain.usecase.ObserveStations
import app.zapitch.domain.usecase.ToggleFavorite
import app.zapitch.presentation.guide.GuideNow
import app.zapitch.presentation.player.LastPlayed
import kotlinx.coroutines.flow.Flow

/** What belongs to one profile while it's being used. */
class ProfileServices(
    val catalog: CatalogReader,
    val library: UserLibrary,
    val groups: GroupSelection,
    val observeStations: ObserveStations,
    val toggleFavorite: ToggleFavorite,
    val titles: TitleReader,
    val watch: WatchStore,
    val guide: GuideReader,
    val guideNow: GuideNow,
    val follows: FollowStore,
    val reminders: ReminderStore,
    /** Shared, because working them out takes a moment. */
    val fixtures: Flow<List<Fixture>>,
    val lastPlayed: LastPlayed = LastPlayed(),
)
