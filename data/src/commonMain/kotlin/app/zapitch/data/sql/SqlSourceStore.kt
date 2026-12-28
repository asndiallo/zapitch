package app.zapitch.data.sql

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.Source
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.SourceStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

public class SqlSourceStore(
    private val db: ZapitchDatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : SourceStore {
    private val queries = db.catalogQueries

    override fun sources(): Flow<List<Source>> =
        queries
            .sources { id, name, refreshedAt -> Source(SourceId(id), name, refreshedAt) }
            .asFlow()
            .mapToList(ioDispatcher)

    override suspend fun create(name: String): SourceId =
        withContext(ioDispatcher) {
            queries.transactionWithResult {
                queries.insertSource(name, uid = null)
                SourceId(queries.lastInsertedId().executeAsOne())
            }
        }

    override suspend fun rename(
        source: SourceId,
        name: String,
    ) {
        withContext(ioDispatcher) { queries.renameSource(name, source.value) }
    }

    override suspend fun remove(source: SourceId): Unit =
        withContext(ioDispatcher) {
            queries.transaction {
                with(db.profileQueries) {
                    detachSource(source.value)
                    deleteSelectionsOfSource(source.value)
                    deleteFavoritesOfSource(source.value)
                    deleteRecentsOfSource(source.value)
                    deleteChosenVariantsOfSource(source.value)
                    deleteRemindersOfSource(source.value)
                }
                with(db.titleQueries) {
                    deleteTitleCategories(source.value)
                    deleteTitleLists(source.value)
                    deleteTitles(source.value)
                    deleteMembers(source.value)
                    deleteWatchOfSource(source.value)
                    deletePicturesOfSource(source.value)
                    deleteDetailsOfSource(source.value)
                    deleteMyListOfSource(source.value)
                }
                with(db.guideQueries) {
                    deleteProgrammes(source.value)
                    deleteUnusedProgrammeTitles()
                    deleteGuide(source.value)
                }
                queries.deleteCatalogOf(source)
                queries.deleteSource(source.value)
            }
        }
}
