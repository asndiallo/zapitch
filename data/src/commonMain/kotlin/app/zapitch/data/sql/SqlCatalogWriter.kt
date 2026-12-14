package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.catalog.GuideIds
import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogChannel
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.CatalogWriter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

public class SqlCatalogWriter(
    private val db: ZapitchDatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : CatalogWriter {
    private val queries = db.catalogQueries

    override suspend fun replace(
        source: SourceId,
        categories: List<CatalogCategory>,
        channels: List<CatalogChannel>,
        atEpochMillis: Long,
    ): Unit =
        withContext(ioDispatcher) {
            db.writingFor(source) {
                queries.deleteCatalogOf(source)
                categories.forEachIndexed { position, it ->
                    queries.insertCategory(source.value, it.id, it.name, it.group, position.toLong())
                }
                channels.forEachIndexed { position, channel -> insert(source, channel, position) }
                queries.setRefreshed(atEpochMillis, source.value)
            }
        }

    private fun insert(
        source: SourceId,
        channel: CatalogChannel,
        position: Int,
    ) {
        queries.insertChannel(
            sourceId = source.value,
            id = channel.id,
            name = channel.name,
            logoUrl = channel.logoUrl,
            guideId = GuideIds.normalize(channel.guideId),
            archiveDays = channel.archiveDays.toLong(),
            streamRef = channel.stream.ref,
            userAgent = channel.stream.headers.userAgent,
            referrer = channel.stream.headers.referrer,
            position = position.toLong(),
            stem = channel.variant?.stem,
            quality = channel.variant?.label.orEmpty(),
            qualityRank = channel.variant?.rank?.toLong() ?: 0,
        )
        channel.stream.catchUp?.let { queries.insertRecordingAddress(source.value, channel.id, it) }
        channel.event?.let { event ->
            queries.insertEvent(
                sourceId = source.value,
                channelId = channel.id,
                title = event.title,
                home = event.teams.getOrNull(0),
                away = event.teams.getOrNull(1),
                sport = event.sport.name,
                startAt = event.start?.epochMillis,
                startPrecision = event.start?.precision?.name,
            )
        }
        channel.categoryIds.forEach { queries.insertChannelCategory(source.value, it, channel.id) }
    }
}
