package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogTitle
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.TitleCategoryKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.TitleWriter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

public class SqlTitleWriter(
    db: ZapitchDatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : TitleWriter {
    private val queries = db.titleQueries

    override suspend fun loadedAt(
        source: SourceId,
        kind: TitleKind,
        categoryId: String?,
    ): Long =
        withContext(ioDispatcher) {
            val query =
                if (categoryId == null) {
                    queries.listLoadedAt(source.value, kind.name)
                } else {
                    queries.categoryLoadedAt(source.value, kind.name, categoryId)
                }
            query.executeAsOneOrNull() ?: 0
        }

    override suspend fun replaceCategories(
        source: SourceId,
        kind: TitleKind,
        categories: List<CatalogCategory>,
        atEpochMillis: Long,
    ): Unit =
        withContext(ioDispatcher) {
            queries.transaction {
                val kept = categories.map { it.id }.toSet()
                queries.categoryIds(source.value, kind.name).executeAsList().filter { it !in kept }.forEach {
                    queries.deleteMembersOfCategory(source.value, kind.name, it)
                    queries.deleteCategory(source.value, kind.name, it)
                }
                categories.forEachIndexed { index, it ->
                    val position = index.toLong()
                    queries.addCategory(source.value, kind.name, it.id, it.name, it.group, position)
                    queries.updateCategory(it.name, it.group, position, source.value, kind.name, it.id)
                }
                queries.addList(source.value, kind.name)
                queries.setListLoaded(atEpochMillis, source.value, kind.name)
            }
        }

    override suspend fun replaceTitles(
        category: TitleCategoryKey,
        titles: List<CatalogTitle>,
        atEpochMillis: Long,
    ): Unit =
        withContext(ioDispatcher) {
            val (source, kind, id) = category
            queries.transaction {
                queries.deleteMembersOfCategory(source.value, kind.name, id)
                titles.forEachIndexed { index, title ->
                    insert(source, kind, title)
                    queries.insertMember(source.value, kind.name, id, title.id, index.toLong())
                }
                queries.setCategoryLoaded(atEpochMillis, source.value, kind.name, id)
            }
        }

    override fun addTitles(
        source: SourceId,
        kind: TitleKind,
        titles: List<CatalogTitle>,
    ) {
        queries.transaction {
            titles.forEach { title ->
                insert(source, kind, title)
                // The provider lists newest first, and higher ids are newer.
                title.categoryIds.forEach { queries.insertMember(source.value, kind.name, it, title.id, -title.id) }
            }
        }
    }

    override suspend fun markComplete(
        source: SourceId,
        kind: TitleKind,
        atEpochMillis: Long,
    ): Unit =
        withContext(ioDispatcher) {
            queries.transaction {
                queries.setAllCategoriesLoaded(atEpochMillis, source.value, kind.name)
                queries.setListComplete(atEpochMillis, source.value, kind.name)
            }
        }

    private fun insert(
        source: SourceId,
        kind: TitleKind,
        title: CatalogTitle,
    ) = queries.insertTitle(
        sourceId = source.value,
        kind = kind.name,
        id = title.id,
        name = title.name,
        posterUrl = title.posterUrl,
        year = title.year?.toLong(),
        rating = title.rating,
        quality = title.quality,
        extension = title.extension,
    )
}
