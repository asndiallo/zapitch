package app.zapitch.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.data.sql.SqlCatalogReader
import app.zapitch.data.sql.SqlFollowStore
import app.zapitch.data.sql.SqlGroupSelection
import app.zapitch.data.sql.SqlGuideReader
import app.zapitch.data.sql.SqlGuideWriter
import app.zapitch.data.sql.SqlPinStore
import app.zapitch.data.sql.SqlProfileCopies
import app.zapitch.data.sql.SqlProfileStore
import app.zapitch.data.sql.SqlReminderStore
import app.zapitch.data.sql.SqlRemovedProfiles
import app.zapitch.data.sql.SqlSimilarTitles
import app.zapitch.data.sql.SqlSourceStore
import app.zapitch.data.sql.SqlTitleDetailsStore
import app.zapitch.data.sql.SqlTitleReader
import app.zapitch.data.sql.SqlTitleWriter
import app.zapitch.data.sql.SqlUserLibrary
import app.zapitch.data.sql.SqlWatchStore
import app.zapitch.domain.catalog.SearchText
import app.zapitch.domain.model.CatalogProgramme
import app.zapitch.domain.model.CatalogTitle
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.ChannelView
import app.zapitch.domain.model.MyListOrder
import app.zapitch.domain.model.PinTries
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.Reminder
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.StreamHeaders
import app.zapitch.domain.model.StreamSpec
import app.zapitch.domain.model.TitleCategoryKey
import app.zapitch.domain.model.TitleDetails
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class MigrationTest {
    private val io = Dispatchers.Unconfined

    private fun migrated(
        vararg statements: String,
        from: Long = 1,
    ): ZapitchDatabase {
        val file = Files.createTempFile("zapitch", ".db").toFile().apply { deleteOnExit() }
        File("src/commonMain/sqldelight/databases/$from.db").copyTo(file, overwrite = true)
        val driver = JdbcSqliteDriver("jdbc:sqlite:${file.path}")
        statements.forEach { driver.execute(null, it, 0) }
        ZapitchDatabase.Schema.migrate(driver, from, ZapitchDatabase.Schema.version)
        return ZapitchDatabase(driver)
    }

    @Test
    fun version1BecomesTheFirstSourceAndProfile() =
        runTest {
            val db =
                migrated(
                    "INSERT INTO category VALUES ('10', 'US| SPORTS', 'US', 0), ('20', 'UK| NEWS', 'UK', 1)",
                    "INSERT INTO channel VALUES (7, '10', 'ESPN', NULL, NULL, 0, '7', 0)",
                    "INSERT INTO favorite VALUES (7)",
                    "INSERT INTO recent VALUES (7, 99)",
                    "INSERT INTO selectedGroup VALUES ('US')",
                )
            assertEquals(
                0,
                SqlSourceStore(db, io)
                    .sources()
                    .first()
                    .single()
                    .refreshedAtEpochMillis,
            )
            val profile = SqlProfileStore(db, io, NameOnlyText).profiles().first().single()
            assertEquals(setOf(SourceId(1)), profile.sources)
            assertEquals(listOf(SourceId(1)), SqlSourceStore(db, io).sources().first().map { it.id })
            val reader = SqlCatalogReader(db, ProfileId(1), io)
            listOf(ChannelQuery.Favorites, ChannelQuery.Recent, ChannelQuery.Search("espn")).forEach {
                assertEquals(listOf(7L), reader.channels(it).first().map { channel -> channel.key.id })
            }
            assertEquals(listOf("US| SPORTS"), reader.visibleCategories().first().map { it.name })
        }

    @Test
    fun version2KeepsChannelsAndAsksForARefresh() =
        runTest {
            val db =
                migrated(
                    "INSERT INTO source VALUES (4, 'S', 99)",
                    "INSERT INTO profile VALUES (6, 'P', 'Sky')",
                    "INSERT INTO profileSource VALUES (6, 4)",
                    "INSERT INTO channel VALUES (4, 7, 'ESPN', NULL, NULL, 0, '7', NULL, NULL, 0)",
                    "INSERT INTO favorite VALUES (6, 4, 7)",
                    from = 2,
                )
            val favorite = SqlCatalogReader(db, ProfileId(6), io).channels(ChannelQuery.Favorites).first().single()
            assertEquals("ESPN" to null, favorite.name to favorite.variant)
            assertEquals(
                0,
                SqlSourceStore(db, io)
                    .sources()
                    .first()
                    .single()
                    .refreshedAtEpochMillis,
            )
        }

    @Test
    fun version3KeepsEverythingAndAsksForARefresh() =
        runTest {
            val db =
                migrated(
                    "INSERT INTO source VALUES (4, 'S', 99)",
                    "INSERT INTO profile VALUES (6, 'P', 'Sky')",
                    "INSERT INTO profileSource VALUES (6, 4)",
                    "INSERT INTO channel VALUES (4, 7, 'ESPN HD', NULL, NULL, 0, '7', NULL, NULL, 0, 'US/ESPN', 'HD', 400)",
                    "INSERT INTO favorite VALUES (6, 4, 7)",
                    "INSERT INTO chosenVariant VALUES (6, 4, 'US/ESPN', 7)",
                    from = 3,
                )
            val favorite = SqlCatalogReader(db, ProfileId(6), io).channels(ChannelQuery.Favorites).first().single()
            assertEquals("HD", favorite.variant?.label)
            assertEquals(setOf(favorite.key), SqlUserLibrary(db, ProfileId(6), io).chosenVariants().first())
            assertEquals(
                0,
                SqlSourceStore(db, io)
                    .sources()
                    .first()
                    .single()
                    .refreshedAtEpochMillis,
            )
        }

    @Test
    fun version4KeepsEverythingWithoutARefresh() =
        runTest {
            val db =
                migrated(
                    "INSERT INTO source VALUES (4, 'S', 99)",
                    "INSERT INTO profile VALUES (6, 'P', 'Sky')",
                    "INSERT INTO profileSource VALUES (6, 4)",
                    "INSERT INTO followedTeam VALUES (6, 'Arsenal')",
                    from = 4,
                )
            assertEquals(
                99,
                SqlSourceStore(db, io)
                    .sources()
                    .first()
                    .single()
                    .refreshedAtEpochMillis,
            )
            assertEquals(setOf("Arsenal"), SqlFollowStore(db, ProfileId(6), io).follows().first().teams)
            assertEquals(
                emptyList(),
                SqlTitleReader(db, ProfileId(6), io).search("x", TitleKind.entries.toSet()).first(),
            )
        }

    @Test
    fun version5KeepsEverythingAndMatchesGuidesWhateverTheirCapitals() =
        runTest {
            val db =
                migrated(
                    "INSERT INTO source VALUES (4, 'S', 99)",
                    "INSERT INTO channel VALUES (4, 7, 'ESPN', NULL, ' ESPN.us', 0, '7', NULL, NULL, 0, NULL, '', 0)",
                    "INSERT INTO watch VALUES (6, 4, 'Movie', 1, 0, 'Film', NULL, NULL, NULL, 5, 10, 3)",
                    "INSERT INTO profile VALUES (6, 'P', 'Sky')",
                    "INSERT INTO profileSource VALUES (6, 4)",
                    from = 5,
                )
            assertEquals(setOf("espn.us"), SqlGuideWriter(db, io).wantedIds(SourceId(4)))
            assertEquals(0, SqlGuideWriter(db, io).loadedAt(SourceId(4)))
            assertEquals(1, SqlWatchStore(db, ProfileId(6), io).history().first().size)
        }

    @Test
    fun version6KeepsChannelsWithoutRecordingAddresses() =
        runTest {
            val db =
                migrated(
                    "INSERT INTO source VALUES (4, 'S', 99)",
                    "INSERT INTO profile VALUES (6, 'P', 'Sky')",
                    "INSERT INTO profileSource VALUES (6, 4)",
                    "INSERT INTO category VALUES (4, '10', 'US| NEWS', 'US', 0)",
                    "INSERT INTO channel VALUES (4, 7, 'News', NULL, 'news', 3, 'http://s/7', 'UA', NULL, 0, NULL, '', 0)",
                    "INSERT INTO channelCategory VALUES (4, '10', 7)",
                    "INSERT INTO favorite VALUES (6, 4, 7)",
                    from = 6,
                )
            val channel = SqlCatalogReader(db, ProfileId(6), io).channels(ChannelQuery.Favorites).first().single()
            assertEquals(3, channel.archiveDays)
            assertEquals(StreamSpec("http://s/7", StreamHeaders("UA")), channel.stream)
        }

    @Test
    fun version7KeepsEverythingAndStartsWithoutReminders() =
        runTest {
            val db =
                migrated(
                    "INSERT INTO source VALUES (4, 'S', 99)",
                    "INSERT INTO profile VALUES (6, 'P', 'Sky')",
                    "INSERT INTO profileSource VALUES (6, 4)",
                    "INSERT INTO favorite VALUES (6, 4, 7)",
                    "INSERT INTO followedTeam VALUES (6, 'Northgate')",
                    from = 7,
                )
            assertEquals(setOf("Northgate"), SqlFollowStore(db, ProfileId(6), io).follows().first().teams)
            val reminders = SqlReminderStore(db, ProfileId(6), io)
            assertEquals(emptyList(), reminders.reminders().first())
            reminders.add(Reminder(ChannelKey(SourceId(4), 7), "News", "Late", 10, 20))
            assertEquals(1, reminders.reminders().first().size)
        }

    @Test
    fun version8KeepsFavoritesInTheirOrderAndAddsNewOnesLast() =
        runTest {
            val db =
                migrated(
                    "INSERT INTO source VALUES (4, 'S', 99)",
                    "INSERT INTO profile VALUES (6, 'P', 'Sky')",
                    "INSERT INTO profileSource VALUES (6, 4)",
                    "INSERT INTO channel(sourceId, id, name, archiveDays, streamRef, position) VALUES (4, 7, 'Zulu', 0, '7', 0)",
                    "INSERT INTO channel(sourceId, id, name, archiveDays, streamRef, position) VALUES (4, 8, 'Alpha', 0, '8', 0)",
                    "INSERT INTO channel(sourceId, id, name, archiveDays, streamRef, position) VALUES (4, 9, 'Mike', 0, '9', 0)",
                    "INSERT INTO favorite VALUES (6, 4, 7)",
                    "INSERT INTO favorite VALUES (6, 4, 8)",
                    from = 8,
                )
            val reader = SqlCatalogReader(db, ProfileId(6), io)

            suspend fun favorites() = reader.channels(ChannelQuery.Favorites).first().map { it.name }
            // By name, as before.
            assertEquals(listOf("Alpha", "Zulu"), favorites())
            SqlUserLibrary(db, ProfileId(6), io).setFavorite(ChannelKey(SourceId(4), 9), true)
            assertEquals(listOf("Alpha", "Zulu", "Mike"), favorites())
        }

    @Test
    fun version9KeepsProfilesWithoutAPinAndTheMoviesTheyCouldSee() =
        runTest {
            val db =
                migrated(
                    "INSERT INTO source VALUES (4, 'S', 99)",
                    "INSERT INTO profile VALUES (6, 'P', 'Sky')",
                    "INSERT INTO profile VALUES (7, 'Q', 'Teal')",
                    "INSERT INTO profileSource VALUES (6, 4)",
                    "INSERT INTO profileSource VALUES (7, 4)",
                    "INSERT INTO category VALUES (4, '1', 'UK| NEWS', 'UK', 0)",
                    "INSERT INTO category VALUES (4, '2', 'FR| INFO', 'FR', 1)",
                    "INSERT INTO selectedGroup VALUES (6, 4, 'UK')",
                    "INSERT INTO titleCategory VALUES (4, 'Movie', 'A', 'EN| A', 'EN', 0, 0)",
                    "INSERT INTO titleCategory VALUES (4, 'Movie', 'B', 'FR| B', 'FR', 1, 0)",
                    from = 9,
                )
            val profile = SqlProfileStore(db, io, NameOnlyText).profiles().first().first()
            assertEquals(false, profile.hasPin)
            assertEquals(false, profile.kids)
            assertEquals(PinTries(), SqlPinStore(db, io).tries(ProfileId(6)))

            suspend fun movies(profile: Long) =
                SqlTitleReader(db, ProfileId(profile), io).categories(TitleKind.Movie).first().map { it.key.id }
            // English films only exist as films, so choosing UK never meant hiding them. French ones follow the choice
            // made for French channels.
            assertEquals(listOf("A"), movies(6))
            assertEquals(
                listOf("UK| NEWS"),
                SqlCatalogReader(db, ProfileId(6), io).visibleCategories().first().map { it.name },
            )
            // Someone who chose nothing still sees everything, and gets no choice made for them.
            assertEquals(listOf("A", "B"), movies(7))
            assertEquals(false, SqlGroupSelection(db, ProfileId(7), io).groups().first().any { it.selected })
        }

    @Test
    fun version15ShowsEachProfileTheSameFilmsAsBefore() =
        runTest {
            val db =
                migrated(
                    "INSERT INTO source VALUES (4, 'S', 99)",
                    "INSERT INTO profile (id, name, color) VALUES (6, 'P', 'Sky')",
                    "INSERT INTO profile (id, name, color) VALUES (7, 'Q', 'Teal')",
                    "INSERT INTO profileSource VALUES (6, 4)",
                    "INSERT INTO profileSource VALUES (7, 4)",
                    "INSERT INTO selectedGroup VALUES (6, 4, 'EN')",
                    "INSERT INTO titleCategory VALUES (4, 'Movie', 'A', 'EN| A', 'EN', 0, 0)",
                    "INSERT INTO titleCategory VALUES (4, 'Movie', 'B', 'FR| B', 'FR', 1, 0)",
                    "INSERT INTO title (sourceId, kind, id, name, quality, extension) VALUES (4, 'Movie', 1, 'Up', '', 'mkv')",
                    "INSERT INTO title (sourceId, kind, id, name, quality, extension) VALUES (4, 'Movie', 2, 'Upside', '', 'mkv')",
                    "INSERT INTO title (sourceId, kind, id, name, quality, extension) VALUES (4, 'Movie', 3, 'Uptown', '', 'mkv')",
                    "INSERT INTO titleInCategory VALUES (4, 'Movie', 'A', 1, 0)",
                    "INSERT INTO titleInCategory VALUES (4, 'Movie', 'B', 2, 0)",
                    from = 15,
                )

            suspend fun found(profile: Long) =
                SqlTitleReader(db, ProfileId(profile), io).search("up", setOf(TitleKind.Movie)).first().map { it.name }
            assertEquals(listOf("Up"), found(6))
            assertEquals(listOf("Up", "Upside", "Uptown"), found(7))
        }

    @Test
    fun version16FindsTheSameChannelsAndFilmsInTheSameOrder() =
        runTest {
            val db =
                migrated(
                    "INSERT INTO source VALUES (4, 'S', 99)",
                    "INSERT INTO profile (id, name, color) VALUES (6, 'P', 'Sky')",
                    "INSERT INTO profileSource VALUES (6, 4)",
                    "INSERT INTO selectedGroup VALUES (6, 4, 'EN')",
                    "INSERT INTO category VALUES (4, '1', 'EN| NEWS', 'EN', 0)",
                    "INSERT INTO category VALUES (4, '2', 'FR| INFO', 'FR', 1)",
                    "INSERT INTO channel (sourceId, id, name, archiveDays, streamRef, position) VALUES (4, 1, 'Zebra', 0, '1', 0)",
                    "INSERT INTO channel (sourceId, id, name, archiveDays, streamRef, position) VALUES (4, 2, 'Arte', 0, '2', 1)",
                    "INSERT INTO channel (sourceId, id, name, archiveDays, streamRef, position) VALUES (4, 3, 'Antenne', 0, '3', 2)",
                    "INSERT INTO channel (sourceId, id, name, archiveDays, streamRef, position) " +
                        "VALUES (4, 4, 'Al Jazeera', 0, '4', 3)",
                    "INSERT INTO channelCategory VALUES (4, '1', 1)",
                    "INSERT INTO channelCategory VALUES (4, '1', 2)",
                    "INSERT INTO channelCategory VALUES (4, '2', 3)",
                    "INSERT INTO channelCategory VALUES (4, '1', 4)",
                    "INSERT INTO titleCategory VALUES (4, 'Movie', 'A', 'EN| A', 'EN', 0, 0)",
                    "INSERT INTO titleCategory VALUES (4, 'Movie', 'B', 'FR| B', 'FR', 1, 0)",
                    "INSERT INTO title (sourceId, kind, id, name, quality, extension) VALUES (4, 'Movie', 1, 'Avatar', '', 'mkv')",
                    "INSERT INTO title (sourceId, kind, id, name, quality, extension) VALUES (4, 'Movie', 2, 'Alien', '', 'mkv')",
                    "INSERT INTO title (sourceId, kind, id, name, quality, extension) VALUES (4, 'Movie', 3, 'Heat', '', 'mkv')",
                    "INSERT INTO title (sourceId, kind, id, name, quality, extension) VALUES (4, 'Movie', 4, 'Amour', '', 'mkv')",
                    "INSERT INTO titleInCategory VALUES (4, 'Movie', 'A', 1, 0)",
                    "INSERT INTO titleInCategory VALUES (4, 'Movie', 'A', 2, 1)",
                    "INSERT INTO titleInCategory VALUES (4, 'Movie', 'A', 3, 2)",
                    "INSERT INTO titleInCategory VALUES (4, 'Movie', 'B', 4, 0)",
                    from = 16,
                )
            val profile = ProfileId(6)

            val channels = SqlCatalogReader(db, profile, io).channels(ChannelQuery.Search("a")).first()
            assertEquals(listOf("Al Jazeera", "Arte", "Zebra"), channels.map { it.name })
            val films = SqlTitleReader(db, profile, io).search("a", setOf(TitleKind.Movie)).first()
            assertEquals(listOf("Heat", "Alien", "Avatar"), films.map { it.name })
        }

    @Test
    fun version14KeepsTheGuideFindableAndFoldsAccentsOnceItLoadsAgain() =
        runTest {
            val db =
                migrated(
                    "INSERT INTO source VALUES (4, 'S', 99)",
                    "INSERT INTO profile (id, name, color) VALUES (6, 'P', 'Sky')",
                    "INSERT INTO profileSource VALUES (6, 4)",
                    "INSERT INTO category VALUES (4, '10', 'FR| INFO', 'FR', 0)",
                    "INSERT INTO channel (sourceId, id, name, guideId, archiveDays, streamRef, position) " +
                        "VALUES (4, 1, 'TF1', 'tf1', 0, '1', 0)",
                    "INSERT INTO channelCategory VALUES (4, '10', 1)",
                    "INSERT INTO guide VALUES (4, 2, 99)",
                    "INSERT INTO programme VALUES (4, 2, 'tf1', 20, 30, 'Le Journal', NULL)",
                    "INSERT INTO programme VALUES (4, 2, 'tf1', 30, 40, 'LE JOURNAL', 'Late')",
                    "INSERT INTO programme VALUES (4, 2, 'tf1', 40, 50, 'Été Indien', NULL)",
                    from = 14,
                )
            val reader = SqlGuideReader(db, ProfileId(6), io)

            suspend fun found(text: String) =
                reader.search(text, fromMillis = 10, limit = 10).map { it.programme.title }
            assertEquals(listOf("Le Journal", "LE JOURNAL"), found("journal"))
            assertEquals(listOf("Été Indien"), found("indien"))

            val guide = SqlGuideWriter(db, io)
            guide.begin(SourceId(4))
            guide.add(SourceId(4), listOf(CatalogProgramme("tf1", Programme("Été Indien", null, 40, 50))))
            guide.finish(SourceId(4), 100)
            assertEquals(listOf("Été Indien"), found("ete"))
            assertEquals(emptyList(), found("journal"))
        }

    @Test
    fun version13KeepsTitlesUndatedUntilTheirListsComeAgain() =
        runTest {
            val db =
                migrated(
                    "INSERT INTO source VALUES (4, 'S', 99)",
                    "INSERT INTO profile VALUES (6, 'P', 'Sky', NULL, NULL, 0, 0, 0, 'Added', 'List')",
                    "INSERT INTO profileSource VALUES (6, 4)",
                    "INSERT INTO titleCategory VALUES (4, 'Movie', 'A', 'EN| A', 'EN', 0, 0)",
                    "INSERT INTO title VALUES (4, 'Movie', 1, 'Night One', NULL, NULL, NULL, '', 'mkv', NULL)",
                    "INSERT INTO titleInCategory VALUES (4, 'Movie', 'A', 1, 0)",
                    from = 13,
                )
            val reader = SqlTitleReader(db, ProfileId(6), io)
            assertEquals(emptyList(), reader.newest(20).first())
            assertEquals(
                listOf(
                    "Night One",
                ),
                reader.titles(TitleCategoryKey(SourceId(4), TitleKind.Movie, "A")).first().map {
                    it.name
                },
            )
            SqlTitleWriter(db, io).addTitles(
                SourceId(4),
                TitleKind.Movie,
                listOf(CatalogTitle(1, listOf("A"), "Night One", addedAtMillis = 5)),
            )
            assertEquals(listOf("Night One"), reader.newest(20).first().map { it.name })
        }

    @Test
    fun version12ShowsChannelsAsTheyWere() =
        runTest {
            val db =
                migrated(
                    "INSERT INTO source VALUES (4, 'S', 99)",
                    "INSERT INTO profile VALUES (6, 'P', 'Sky', NULL, NULL, 0, 0, 0, 'Name')",
                    "INSERT INTO profileSource VALUES (6, 4)",
                    from = 12,
                )
            assertEquals(ChannelView.List, SqlUserLibrary(db, ProfileId(6), io).channelView().first())
            assertEquals(MyListOrder.Name, SqlWatchStore(db, ProfileId(6), io).myListOrder().first())
        }

    @Test
    fun version17KeepsEveryChoiceAndNotesChangesFromThenOn() =
        runTest {
            val db =
                migrated(
                    "INSERT INTO source VALUES (4, 'S', 99), (5, 'T', 99)",
                    "INSERT INTO profile(id, name, color) VALUES (6, 'P', 'Sky'), (7, 'Q', 'Sky')",
                    "INSERT INTO profileSource VALUES (6, 4), (6, 5)",
                    "INSERT INTO favorite VALUES (6, 4, 1, 1)",
                    from = 17,
                )
            val ids =
                db.catalogQueries
                    .sourceUids()
                    .executeAsList()
                    .map { it.uid } +
                    listOf(6L, 7L).map { db.profileQueries.uid(it).executeAsOne() }
            assertEquals(4, ids.filter { it.length == 32 }.toSet().size, "each has its own")
            val library = SqlUserLibrary(db, ProfileId(6), io)
            assertEquals(setOf(ChannelKey(SourceId(4), 1)), library.favorites().first())
            assertEquals(0, db.changeQueries.lastId().executeAsOne(), "what was there isn't a change")
            library.setFavorite(ChannelKey(SourceId(4), 1), false)
            assertEquals(1, db.changeQueries.lastId().executeAsOne())
        }

    @Test
    fun version21KeepsProfilesAndStartsKeepingRemovedOnes() =
        runTest {
            val db =
                migrated(
                    "INSERT INTO source(id, name, uid) VALUES (4, 'S', 's4')",
                    "INSERT INTO profile(id, name, color, uid) VALUES (6, 'P', 'Sky', 'p6'), (7, 'Q', 'Sky', 'p7')",
                    "INSERT INTO profileSource(profileId, sourceId) VALUES (6, 4), (7, 4)",
                    from = 21,
                )
            val store = SqlProfileStore(db, io, NameOnlyText)
            val removed = SqlRemovedProfiles(db, NameOnlyText, SqlProfileCopies(db, io), io)
            assertEquals(listOf("P", "Q"), store.profiles().first().map { it.name })
            assertEquals(emptyList(), removed.all().first())
            store.remove(ProfileId(6))
            assertEquals(listOf("P"), removed.all().first().map { it.name })
        }

    @Test
    fun version20KeepsMyListAndStartsSavingDetails() =
        runTest {
            val db =
                migrated(
                    "INSERT INTO source(id, name, uid) VALUES (4, 'S', 's4')",
                    "INSERT INTO profile(id, name, color, uid) VALUES (6, 'P', 'Sky', 'p6')",
                    "INSERT INTO profileSource(profileId, sourceId) VALUES (6, 4)",
                    "INSERT INTO myList VALUES (6, 4, 'Movie', 1, 'Film', NULL, 2001, NULL, '', 'mkv', 1)",
                    from = 20,
                )
            assertEquals(listOf("Film"), SqlWatchStore(db, ProfileId(6), io).myList().first().map { it.name })
            val store = SqlTitleDetailsStore(db, io)
            val key = TitleKey(SourceId(4), TitleKind.Movie, 1)
            assertEquals(null, store.saved(key))
            store.save(key, TitleDetails("Plot"), 5)
            assertEquals("Plot", store.saved(key)?.details?.plot)
        }

    @Test
    fun version19KeepsWhatWasWatchedAndLearnsPictures() =
        runTest {
            val db =
                migrated(
                    "INSERT INTO source(id, name, uid) VALUES (4, 'S', 's4')",
                    "INSERT INTO profile(id, name, color, uid) VALUES (6, 'P', 'Sky', 'p6')",
                    "INSERT INTO profileSource(profileId, sourceId) VALUES (6, 4)",
                    "INSERT INTO watch VALUES (6, 4, 'Movie', 1, 0, 'Film', NULL, NULL, NULL, 40000, 100000, 3)",
                    from = 19,
                )
            val store = SqlWatchStore(db, ProfileId(6), io)
            assertEquals(listOf("Film" to null), store.continueWatching().first().map { it.name to it.backdropUrl })
            db.titleQueries.setPicture(4, "Movie", 1, "wide")
            assertEquals(
                "wide",
                store
                    .continueWatching()
                    .first()
                    .single()
                    .backdropUrl,
            )
        }

    @Test
    fun version18TellsWhetherThereIsAProfileFromItsName() =
        runTest {
            val db =
                migrated(
                    "INSERT INTO source(id, name, uid) VALUES (4, 'S', 's4')",
                    "INSERT INTO profile(id, name, color, uid) VALUES (6, 'P', 'Sky', 'p6'), (7, 'Q', 'Sky', 'p7')",
                    "UPDATE profile SET name = 'R' WHERE id = 6",
                    "DELETE FROM profile WHERE id = 7",
                    // Restored from a backup, under another number.
                    "INSERT INTO profile(id, name, color, uid) VALUES (8, 'Q', 'Sky', 'p7')",
                    "UPDATE change SET at = 10 * id",
                    from = 18,
                )
            val changes = db.changeQueries

            fun of(uid: String) = changes.changeOf(0, 0, "profile", uid).executeAsOne().deleted
            assertEquals(listOf(0L, 0L), listOf("p6", "p7").map(::of))
            assertEquals(emptyList(), changes.removals().executeAsList())
            assertEquals(1, changes.changesOfProfile(6, 0).executeAsList().count { it.kind == "profileName" })
            assertEquals(1, changes.changesOfSource(4).executeAsList().size)
            db.profileQueries.updateProfile("Z", "Sky", 6)
            db.profileQueries.deleteProfile(8)
            assertEquals(1, of("p7"))
            assertEquals(0, of("p6"), "another name says nothing about that")
            assertEquals(1, changes.log().executeAsList().size)
        }

    @Test
    fun version11KeepsMyListInTheOrderItHad() =
        runTest {
            val db =
                migrated(
                    "INSERT INTO source VALUES (4, 'S', 99)",
                    "INSERT INTO profile VALUES (6, 'P', 'Sky', NULL, NULL, 0, 0, 0)",
                    "INSERT INTO profileSource VALUES (6, 4)",
                    "INSERT INTO myList VALUES (6, 4, 'Movie', 1, 'Old', NULL, 2001, NULL, '', 'mkv', 1)",
                    "INSERT INTO myList VALUES (6, 4, 'Show', 2, 'New', NULL, 2020, NULL, '', 'mkv', 2)",
                    from = 11,
                )
            val list = SqlWatchStore(db, ProfileId(6), io)
            assertEquals(MyListOrder.Added, list.myListOrder().first())
            assertEquals(listOf("New", "Old"), list.myList().first().map { it.name })
        }

    @Test
    fun version10KeepsMoviesFindableAndStartsWithoutGenres() =
        runTest {
            val db =
                migrated(
                    "INSERT INTO source VALUES (4, 'S', 99)",
                    "INSERT INTO profile VALUES (6, 'P', 'Sky', NULL, NULL, 0, 0, 0)",
                    "INSERT INTO profileSource VALUES (6, 4)",
                    "INSERT INTO titleCategory VALUES (4, 'Movie', 'A', 'EN| A', 'EN', 0, 0)",
                    "INSERT INTO title VALUES (4, 'Movie', 1, 'Night One', NULL, NULL, NULL, '', 'mkv')",
                    "INSERT INTO title VALUES (4, 'Movie', 2, 'Night Two', NULL, NULL, NULL, '', 'mkv')",
                    "INSERT INTO titleInCategory VALUES (4, 'Movie', 'A', 1, 0)",
                    "INSERT INTO titleInCategory VALUES (4, 'Movie', 'A', 2, 1)",
                    from = 10,
                )
            val reader = SqlTitleReader(db, ProfileId(6), io)
            val one = TitleKey(SourceId(4), TitleKind.Movie, 1)
            assertEquals(2, reader.search("night", setOf(TitleKind.Movie)).first().size)
            val similar = SqlSimilarTitles(db, ProfileId(6), io)
            assertEquals(emptyList(), similar.sameThemes(one, max = 10))
            assertEquals(listOf(2L), similar.sameCategory(one, max = 10).map { it.key.id })
        }

    @Test
    fun version22StillFindsTitlesBeforeTheirListIsDownloadedAgain() =
        runTest {
            val names = listOf("Amélie", "Spider-Man", "Ocean''s Eleven", "Night Train", "???")
            val titles =
                names.mapIndexed { id, name ->
                    "INSERT INTO title VALUES (4, 'Movie', $id, '$name', NULL, NULL, NULL, '', 'mkv', NULL, NULL)"
                }
            val db =
                migrated(
                    "INSERT INTO source(id, name, uid) VALUES (4, 'S', 's4')",
                    "INSERT INTO profile(id, name, color, uid) VALUES (6, 'P', 'Sky', 'p6')",
                    "INSERT INTO profileSource VALUES (6, 4)",
                    *titles.toTypedArray(),
                    from = 22,
                )
            val reader = SqlTitleReader(db, ProfileId(6), io)
            val typed = listOf("amelie", "spiderman", "oceans eleven", "NIGHT", "???")
            assertEquals(
                names.map { it.replace("''", "'") },
                typed.map { text ->
                    reader
                        .search(text, setOf(TitleKind.Movie))
                        .first()
                        .single()
                        .name
                },
            )
            val stored = db.titleQueries.nearNames("", "", "", "", "", "", "", "", "", "").executeAsList()
            assertEquals(names.map { SearchText.of(it.replace("''", "'")) }.toSet(), stored.toSet())
        }

    @Test
    fun emptyVersion1StaysEmpty() =
        runTest {
            val db = migrated()
            assertEquals(
                0,
                SqlProfileStore(db, io, NameOnlyText).profiles().first().size +
                    SqlSourceStore(db, io).sources().first().size,
            )
        }
}
