package app.zapitch.core

import app.zapitch.domain.port.SyncStore
import app.zapitch.domain.usecase.GatherChanges
import app.zapitch.domain.usecase.MergeChanges
import app.zapitch.presentation.sync.SyncReply
import app.zapitch.presentation.sync.SyncTalk
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Says how far it has heard the other device, and what's new here since that one heard of it. */
internal class DeviceTalk(
    private val store: SyncStore,
    private val gather: GatherChanges,
    private val merge: MergeChanges,
    private val dispatcher: CoroutineDispatcher,
) : SyncTalk {
    /** Two devices may talk to this one at once, and each merge reads what's here before it writes. */
    private val turn = Mutex()

    override fun changes(): Flow<Long> = store.lastChange()

    override suspend fun start(): String =
        withContext(dispatcher) { SyncText.of(SyncMessage(store.heard(), changes = null)) }

    override suspend fun reply(said: String): SyncReply? =
        withContext(dispatcher) {
            val theirs = SyncText.message(said) ?: return@withContext null
            turn.withLock {
                theirs.changes?.let { merge(it) }
                val mine = SyncMessage(store.heard(), gather(theirs.heard))
                SyncReply(SyncText.of(mine), done = mine.leavesNothingAfter(theirs))
            }
        }

    private fun SyncMessage.leavesNothingAfter(theirs: SyncMessage): Boolean {
        val told = theirs.changes ?: return false
        val mine = changes ?: return false
        return heard.upTo[told.log] == told.upTo && theirs.heard.upTo[mine.log] == mine.upTo
    }
}
