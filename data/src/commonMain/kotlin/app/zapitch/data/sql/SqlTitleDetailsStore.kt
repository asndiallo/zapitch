package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.TitleDetails
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.port.SavedTitleDetails
import app.zapitch.domain.port.TitleDetailsStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

public class SqlTitleDetailsStore(
    private val db: ZapitchDatabase,
    private val ioDispatcher: CoroutineDispatcher,
    private val maxCharacters: Long = MAX_CHARACTERS,
) : TitleDetailsStore {
    private val queries = db.titleQueries

    override suspend fun saved(key: TitleKey): SavedTitleDetails? =
        withContext(ioDispatcher) {
            queries.savedDetails(key.source.value, key.kind.name, key.id).executeAsOneOrNull()?.let { row ->
                TitleDetailsText.read(row.details)?.let { SavedTitleDetails(it, row.savedAt) }
            }
        }

    override suspend fun save(
        key: TitleKey,
        details: TitleDetails,
        atEpochMillis: Long,
    ): Unit =
        withContext(ioDispatcher) {
            val text = TitleDetailsText.write(details)
            if (text.length > MAX_CHARACTERS_EACH) return@withContext
            queries.transaction {
                queries.saveDetails(
                    sourceId = key.source.value,
                    kind = key.kind.name,
                    titleId = key.id,
                    savedAt = atEpochMillis,
                    size = text.length.toLong(),
                    details = text,
                )
                var total = 0L
                queries.savedDetailsSizes().executeAsList().forEach {
                    total += it.size
                    if (total > maxCharacters) queries.deleteDetails(it.id)
                }
            }
        }

    private companion object {
        /** Thousands of movies, or hundreds of long shows, in about 8 MB. */
        const val MAX_CHARACTERS = 8_000_000L

        /** Android reads a row through a window of 2 MB, and a character can take three bytes. */
        const val MAX_CHARACTERS_EACH = 500_000
    }
}
