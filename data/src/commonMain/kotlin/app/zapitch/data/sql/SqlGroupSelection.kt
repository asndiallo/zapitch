package app.zapitch.data.sql

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.CategoryGroup
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.GroupSelection
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

public class SqlGroupSelection(
    db: ZapitchDatabase,
    private val profile: ProfileId,
    private val ioDispatcher: CoroutineDispatcher,
) : GroupSelection {
    private val queries = db.profileQueries

    override fun groups(): Flow<List<CategoryGroup>> =
        queries
            .groups(profile.value) { source, name, count, selected ->
                CategoryGroup(SourceId(source), name, count.toInt(), selected)
            }.asFlow()
            .mapToList(ioDispatcher)

    override suspend fun setSelected(
        group: CategoryGroup,
        selected: Boolean,
    ) {
        withContext(ioDispatcher) {
            if (selected) {
                queries.selectGroup(profile.value, group.source.value, group.name)
            } else {
                queries.deselectGroup(profile.value, group.source.value, group.name)
            }
        }
    }

    override suspend fun clearSelection() {
        withContext(ioDispatcher) { queries.deleteSelectionsOfProfile(profile.value) }
    }
}
