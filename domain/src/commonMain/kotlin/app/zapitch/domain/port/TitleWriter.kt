package app.zapitch.domain.port

import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogTitle
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.TitleCategoryKey
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind

public interface TitleWriter {
    /** When the list was last loaded, or 0. A null [categoryId] means the list of categories. */
    public suspend fun loadedAt(
        source: SourceId,
        kind: TitleKind,
        categoryId: String?,
    ): Long

    /** Keeps the titles of categories that still exist. */
    public suspend fun replaceCategories(
        source: SourceId,
        kind: TitleKind,
        categories: List<CatalogCategory>,
        atEpochMillis: Long,
    )

    /**
     * [datedAfterMillis]: older dates are left out. Only recent ones are read, and fewer dates keep newest-first cheap to
     * keep up to date.
     */
    public suspend fun replaceTitles(
        category: TitleCategoryKey,
        titles: List<CatalogTitle>,
        atEpochMillis: Long,
        datedAfterMillis: Long = 0,
    )

    /** Adds without removing, for loading everything in parts. */
    public fun addTitles(
        source: SourceId,
        kind: TitleKind,
        titles: List<CatalogTitle>,
        datedAfterMillis: Long = 0,
    )

    /** Remembers a title's genre, learned from its details, to find others like it. */
    public suspend fun setGenre(
        key: TitleKey,
        genre: String,
    )

    /** Remembers a title's wide picture, learned from its details, for cards that show it later. */
    public suspend fun setPicture(
        key: TitleKey,
        url: String,
    )

    public suspend fun markComplete(
        source: SourceId,
        kind: TitleKind,
        atEpochMillis: Long,
    )
}
