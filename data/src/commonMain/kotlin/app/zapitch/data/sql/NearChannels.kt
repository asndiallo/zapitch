package app.zapitch.data.sql

import app.cash.sqldelight.db.QueryResult
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.catalog.ChannelWords
import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.ProfileId
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Channels whose name is nearly what was typed, for one profile. Runs on the caller's thread. It reads every name, so
 * nothing more is kept for each channel: a refresh writes them all again, and few searches need this.
 */
internal class NearChannels(
    db: ZapitchDatabase,
    private val profile: ProfileId,
) {
    private val queries = db.profileQueries

    /** Those that differ in accents, marks and spaces. Only when they're fewer than [few], those with mistakes too. */
    suspend fun find(
        text: String,
        few: Int,
        max: Int,
    ): List<Channel> {
        val matches = matches(ChannelWords.of(text) ?: return emptyList())
        val found = ArrayList<Channel>()
        for (mistakes in matches.keys.sorted()) {
            if (mistakes > 0 && found.size >= few) break
            for (names in matches.getValue(mistakes).chunked(MAX_SQL_VARIABLES)) {
                currentCoroutineContext().ensureActive()
                if (found.size < max) found += queries.channelsNamed(profile.value, names, channelOf).executeAsList()
            }
        }
        return found.take(max)
    }

    /** Names by how many mistakes they take, each in the order of names. */
    private suspend fun matches(words: ChannelWords): Map<Int, List<String>> {
        val context = currentCoroutineContext()
        val matches = HashMap<Int, MutableList<String>>()
        queries.channelNames().execute { cursor ->
            var read = 0
            while (cursor.next().value) {
                if (read++ % NAMES_A_TURN == 0) context.ensureActive()
                val name = checkNotNull(cursor.getString(0))
                words.mistakesIn(name)?.let { matches.getOrPut(it, ::ArrayList) += name }
            }
            QueryResult.Unit
        }
        return matches
    }

    private companion object {
        /** SQLite allows 999 in the versions some TVs have. */
        const val MAX_SQL_VARIABLES = 500
        const val NAMES_A_TURN = 500
    }
}
