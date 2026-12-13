package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.SourceId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * For what [block] deletes because it's old, not because the person asked: every device does that for itself, and a
 * note of each would add up forever.
 */
internal fun ZapitchDatabase.tidying(block: () -> Unit) {
    transaction {
        val last = changeQueries.lastId().executeAsOne()
        block()
        changeQueries.forgetAfter(last)
    }
}

/** Once [kind] is saved elsewhere, it's noted even if whoever saved it has left. */
internal suspend fun ZapitchDatabase.noteSource(
    source: SourceId,
    kind: String,
    dispatcher: CoroutineDispatcher,
) {
    withContext(NonCancellable + dispatcher) { changeQueries.note(0, source.value, kind, item = "", deleted = 0) }
}
