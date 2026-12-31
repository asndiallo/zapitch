package app.zapitch.core

import app.zapitch.domain.model.Fixture
import app.zapitch.domain.port.CatalogReader
import app.zapitch.domain.port.FollowStore
import app.zapitch.domain.port.GroupSelection
import app.zapitch.domain.port.GuideReader
import app.zapitch.domain.port.ReminderStore
import app.zapitch.domain.port.TitleReader
import app.zapitch.domain.port.UserLibrary
import app.zapitch.domain.port.WatchStore
import app.zapitch.domain.usecase.FindByTopic
import app.zapitch.domain.usecase.FindSimilarTitles
import app.zapitch.domain.usecase.ObserveStations
import app.zapitch.domain.usecase.SuggestTitles
import app.zapitch.domain.usecase.ToggleFavorite
import app.zapitch.presentation.guide.GuideNow
import app.zapitch.presentation.player.LastPlayed
import kotlinx.coroutines.flow.Flow

/** What belongs to one profile while it's being used. */
public class ProfileServices(
    public val catalog: CatalogReader,
    public val library: UserLibrary,
    public val groups: GroupSelection,
    public val observeStations: ObserveStations,
    public val toggleFavorite: ToggleFavorite,
    public val titles: TitleReader,
    public val watch: WatchStore,
    public val findSimilar: FindSimilarTitles,
    public val suggest: SuggestTitles,
    public val findByTopic: FindByTopic,
    public val guide: GuideReader,
    public val guideNow: GuideNow,
    public val follows: FollowStore,
    public val reminders: ReminderStore,
    /** Shared, because working them out takes a moment. */
    public val fixtures: Flow<List<Fixture>>,
    public val lastPlayed: LastPlayed = LastPlayed(),
)
