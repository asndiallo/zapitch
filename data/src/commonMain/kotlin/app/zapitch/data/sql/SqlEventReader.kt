package app.zapitch.data.sql

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.zapitch.data.db.Broadcasts
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.Broadcast
import app.zapitch.domain.model.EventTime
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.Sport
import app.zapitch.domain.model.SportsEvent
import app.zapitch.domain.model.TimePrecision
import app.zapitch.domain.port.EventReader
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

public class SqlEventReader(
    db: ZapitchDatabase,
    private val profile: ProfileId,
    private val ioDispatcher: CoroutineDispatcher,
) : EventReader {
    private val queries = db.profileQueries

    override fun broadcasts(): Flow<List<Broadcast>> =
        queries
            .broadcasts(profile.value)
            .asFlow()
            .mapToList(ioDispatcher)
            .map { rows -> rows.map(::toBroadcast) }

    private fun toBroadcast(row: Broadcasts) =
        Broadcast(
            channel =
                channelOf(
                    row.sourceId,
                    row.id,
                    row.name,
                    row.logoUrl,
                    row.guideId,
                    row.archiveDays,
                    row.streamRef,
                    row.userAgent,
                    row.referrer,
                    row.position,
                    row.stem,
                    row.quality,
                    row.qualityRank,
                    row.catchUp,
                ),
            event =
                SportsEvent(
                    title = row.title,
                    teams = listOfNotNull(row.home, row.away),
                    sport = Sport.entries.firstOrNull { it.name == row.sport } ?: Sport.Other,
                    start = row.startAt?.let { EventTime(it, precision(row.startPrecision)) },
                ),
        )

    private fun precision(name: String?): TimePrecision =
        TimePrecision.entries.firstOrNull { it.name == name } ?: TimePrecision.Undated
}
