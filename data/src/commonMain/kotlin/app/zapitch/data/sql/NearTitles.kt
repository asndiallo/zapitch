package app.zapitch.data.sql

import app.cash.sqldelight.db.QueryResult
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.catalog.NearName
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleKind
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Titles whose name is nearly what was typed, for one profile. Runs on the caller's thread. */
internal class NearTitles(
    db: ZapitchDatabase,
    private val profile: ProfileId,
) {
    private class Match(
        val name: String,
        val mistakes: Int,
    )

    private val queries = db.titleQueries

    /** Fewest mistakes first, then shortest name, for text as it's searched. */
    suspend fun find(
        searched: String,
        kinds: Set<TitleKind>,
    ): List<Title> {
        val name = NearName.of(searched) ?: return emptyList()
        val matches = matches(name).sortedBy { it.mistakes }
        val found = ArrayList<Title>()
        val kindNames = kinds.map { it.name }
        // Best first, until there are enough, so few titles are read.
        for (match in matches) {
            currentCoroutineContext().ensureActive()
            found += queries.searchedExactly(match.name, kindNames, profile.value, ::titleOf).executeAsList()
            if (found.size >= MAX_FOUND) break
        }
        return found.take(MAX_FOUND)
    }

    /** Compares names as they're read: tens of thousands can have a piece of a word, and few are kept. */
    private suspend fun matches(name: NearName): List<Match> {
        val context = currentCoroutineContext()
        val matches = ArrayList<Match>()
        val first = padded(name.pieces.first())
        val second = padded(name.pieces.getOrElse(1) { name.pieces.first() })
        var last = ""
        queries
            .nearNames(
                first[0],
                first[1],
                first[2],
                first[3],
                first[4],
                second[0],
                second[1],
                second[2],
                second[3],
                second[4],
            ).execute { cursor ->
                while (cursor.next().value) {
                    val searched = checkNotNull(cursor.getString(0))
                    if (searched != last) {
                        context.ensureActive()
                        last = searched
                        name.mistakesIn(searched)?.let { matches += Match(searched, it) }
                    }
                }
                QueryResult.Unit
            }
        return matches
    }

    private fun padded(pieces: List<String>) = List(NearName.MAX_PIECES) { pieces.getOrElse(it) { pieces.first() } }

    private companion object {
        const val MAX_FOUND = 100
    }
}
