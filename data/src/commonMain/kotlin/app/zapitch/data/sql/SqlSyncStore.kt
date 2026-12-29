package app.zapitch.data.sql

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToOne
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.data.sql.ChangeKinds.GUIDES
import app.zapitch.data.sql.ChangeKinds.LOGIN
import app.zapitch.data.sql.ChangeKinds.PREFERENCES
import app.zapitch.data.sql.ChangeKinds.PROFILE
import app.zapitch.data.sql.ChangeKinds.SOURCE
import app.zapitch.data.sql.ChangeKinds.SOURCE_NAME
import app.zapitch.domain.model.ChangeLog
import app.zapitch.domain.model.DeviceChanges
import app.zapitch.domain.model.Heard
import app.zapitch.domain.model.SharedId
import app.zapitch.domain.model.SharedNames
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.SourceTimes
import app.zapitch.domain.model.SyncedSource
import app.zapitch.domain.port.SyncStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

public class SqlSyncStore(
    private val db: ZapitchDatabase,
    private val ioDispatcher: CoroutineDispatcher,
    private val text: ProfileText,
) : SyncStore {
    private val changes = db.changeQueries
    private val notes = SyncNotes(db)
    private val profiles = MyProfiles(db)

    override fun lastChange(): Flow<Long> =
        changes
            .lastId()
            .asFlow()
            .mapToOne(ioDispatcher)
            .distinctUntilChanged()

    override suspend fun heard(): Heard = withContext(ioDispatcher) { db.transactionWithResult { heardSoFar() } }

    private fun heardSoFar() =
        Heard(
            by = ChangeLog(changes.log().executeAsOne()),
            upTo = changes.heard { log, upTo -> ChangeLog(log) to requireNotNull(upTo) }.executeAsList().toMap(),
        )

    override suspend fun changes(heard: Heard): DeviceChanges =
        withContext(ioDispatcher) {
            db.transactionWithResult {
                val log = heardSoFar().by
                DeviceChanges(
                    log = log,
                    upTo = changes.lastId().executeAsOne(),
                    sources = sources(),
                    profiles = profiles.all().map { profiles.changed(it, heard.upTo[log]) },
                    removedSources = removedSinceMeeting(SOURCE, heard.by),
                    removedProfiles = removedSinceMeeting(PROFILE, heard.by),
                    preferencesAt = notes.timeOf(PREFERENCES),
                )
            }
        }

    override suspend fun meet(other: ChangeLog): SyncStore.Here =
        withContext(ioDispatcher) {
            db.transactionWithResult {
                changes.meet(other.id)
                SyncStore.Here(sources(), notes.removals(SOURCE, other), notes.timeOf(PREFERENCES))
            }
        }

    private fun sources(): List<SyncedSource> {
        val ids =
            db.catalogQueries
                .sourceUids()
                .executeAsList()
                .associate { it.id to SharedId(it.uid) }
        return db.catalogQueries.sources().executeAsList().map { source ->
            val names = notes.names(ids.getValue(source.id))
            val times = changes.changesOfSource(source.id).executeAsList().associate { it.kind to it.at }
            val at =
                SourceTimes(
                    notes.timeOf(SOURCE, names.id.value),
                    times[SOURCE_NAME] ?: 0,
                    times[LOGIN] ?: 0,
                    times[GUIDES] ?: 0,
                )
            SyncedSource(SourceId(source.id), names, source.name, account = null, guides = emptyList(), at)
        }
    }

    private fun removedSinceMeeting(
        kind: String,
        other: ChangeLog,
    ): Map<SharedId, Long> = notes.removals(kind, other).filterValues { it.sinceMet }.mapValues { it.value.at }

    override suspend fun settle(
        source: SourceId,
        names: SharedNames,
        at: SourceTimes,
    ): Unit =
        withContext(ioDispatcher) {
            db.transaction {
                val id = source.value
                val uid = db.catalogQueries.sourceUid(id).executeAsOne()
                db.catalogQueries.setSourceUid(names.id.value, id)
                notes.settle(SOURCE, uid, names, at.added)
                notes.note(0, id, SOURCE_NAME, "", removed = false, at.name)
                notes.note(0, id, LOGIN, "", removed = false, at.login)
                notes.note(0, id, GUIDES, "", removed = false, at.guides)
            }
        }

    override suspend fun loadAgain(source: SourceId): Unit =
        withContext(ioDispatcher) {
            db.transaction {
                db.catalogQueries.loadAgain(source.value)
                db.guideQueries.loadGuideAgain(source.value)
            }
        }

    override suspend fun loadGuideAgain(source: SourceId): Unit =
        withContext(ioDispatcher) { db.guideQueries.loadGuideAgain(source.value) }

    override suspend fun settleRemoval(
        names: SharedNames,
        at: Long,
    ): Unit = withContext(ioDispatcher) { db.transaction { notes.settleRemoval(SOURCE, names, at) } }

    override suspend fun hearAgain(): Unit = withContext(ioDispatcher) { changes.hearAgain() }

    override suspend fun settlePreferences(at: Long): Unit =
        withContext(ioDispatcher) { db.transaction { notes.note(0, 0, PREFERENCES, "", removed = false, at) } }

    override suspend fun merge(
        changes: DeviceChanges,
        sources: Map<SourceId, SourceId>,
        complete: Boolean,
    ): Unit =
        withContext(ioDispatcher) {
            db.transaction {
                val merge = ProfilesMerge(db, changes, sources, text).also { it() }
                if (!merge.whole) this@SqlSyncStore.changes.hearAgain()
                if (complete && merge.whole) this@SqlSyncStore.changes.hear(upTo = changes.upTo, log = changes.log.id)
            }
        }

    override suspend fun fold(
        source: SourceId,
        into: SourceId,
    ): Unit =
        withContext(ioDispatcher) {
            db.transaction {
                profiles.all().forEach { ProfileMerge(db, it, profiles.changed(it), mapOf(source to into))() }
            }
        }
}
