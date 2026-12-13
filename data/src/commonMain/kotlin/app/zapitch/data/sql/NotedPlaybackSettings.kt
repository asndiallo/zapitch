package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.PlaybackSettings
import app.zapitch.domain.port.PlaybackSettingsStore
import app.zapitch.domain.usecase.taste
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** [store], noting when one that's for every device changes, which the database can't see. */
public class NotedPlaybackSettings(
    private val store: PlaybackSettingsStore,
    private val db: ZapitchDatabase,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
) : PlaybackSettingsStore by store {
    /** The note waits for its turn elsewhere, as the database may be busy with a large download. */
    override fun update(settings: PlaybackSettings) {
        val before =
            store.settings.value
                .taste()
        store.update(settings)
        if (settings.taste() !=
            before
        ) {
            scope.launch(ioDispatcher) { db.changeQueries.note(0, 0, ChangeKinds.PREFERENCES, "", deleted = 0) }
        }
    }
}
