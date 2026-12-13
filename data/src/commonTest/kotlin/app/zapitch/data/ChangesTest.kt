package app.zapitch.data

import app.cash.sqldelight.db.QueryResult
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.data.sql.SqlCatalogWriter
import app.zapitch.data.sql.SqlFollowStore
import app.zapitch.data.sql.SqlGroupSelection
import app.zapitch.data.sql.SqlPinStore
import app.zapitch.data.sql.SqlProfileStore
import app.zapitch.data.sql.SqlReminderStore
import app.zapitch.data.sql.SqlSourceStore
import app.zapitch.data.sql.SqlUserLibrary
import app.zapitch.data.sql.SqlWatchStore
import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogChannel
import app.zapitch.domain.model.CategoryGroup
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelView
import app.zapitch.domain.model.ContinueItem
import app.zapitch.domain.model.HashedPin
import app.zapitch.domain.model.MyListOrder
import app.zapitch.domain.model.PinTries
import app.zapitch.domain.model.PlayableKey
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.Reminder
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Sport
import app.zapitch.domain.model.StreamSpec
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What's noted for the person's other devices when a choice changes. */
class ChangesTest {
    private val driver = memoryDriver()
    private val db = ZapitchDatabase(driver)
    private val io = Dispatchers.Unconfined
    private val sources = SqlSourceStore(db, io)
    private val profiles = SqlProfileStore(db, io)

    @AfterTest
    fun close() = driver.close()

    private fun texts(sql: String): List<String> =
        driver
            .executeQuery(
                null,
                sql,
                { cursor ->
                    val rows = mutableListOf<String>()
                    while (cursor.next().value) rows += cursor.getString(0).orEmpty()
                    QueryResult.Value(rows.toList())
                },
                0,
            ).value

    /** As "favorite 7", or "-favorite 7" once it's gone, in the order they were made. */
    private fun changes() =
        texts("SELECT CASE deleted WHEN 1 THEN '-' ELSE '' END || kind || ' ' || item FROM change ORDER BY id")
            .map { it.trim() }

    private fun startOver() = db.changeQueries.forgetAll()

    private suspend fun start(): Pair<ProfileId, SourceId> {
        val source = sources.create("S")
        val profile = profiles.create("P", ProfileColor.Sky, setOf(source))
        startOver()
        return profile to source
    }

    private suspend fun noted(act: suspend () -> Unit): List<String> {
        startOver()
        act()
        return changes()
    }

    @Test
    fun everyChoiceIsNotedAndSoIsUndoingIt() =
        runTest {
            val (profile, source) = start()
            val channel = ChannelKey(source, 7)
            val library = SqlUserLibrary(db, profile, io)
            val watch = SqlWatchStore(db, profile, io)
            val follows = SqlFollowStore(db, profile, io)
            val groups = SqlGroupSelection(db, profile, io)
            val reminders = SqlReminderStore(db, profile, io)
            val film = Title(TitleKey(source, TitleKind.Movie, 3), "Glass Meadow")
            val show = TitleKey(source, TitleKind.Show, 4)
            val episode = ContinueItem(PlayableKey(show, 72), "Winter Signal", null, 1, 2, Progress(1, 2))
            val reminder = Reminder(channel, "Harbor", "Evening Report", 5, 6)
            val group = CategoryGroup(source, "US", 1, selected = false)

            suspend fun check(
                item: String,
                act: suspend (Boolean) -> Unit,
            ) {
                assertEquals(listOf(item), noted { act(true) })
                act(false)
                assertEquals(listOf("-$item"), changes(), "one row for each thing")
            }
            check("favorite 7") { library.setFavorite(channel, it) }
            check("recent 7") { if (it) library.markWatched(channel, 1) else library.forgetWatched(setOf(channel)) }
            check("myList Movie/3") { watch.setInMyList(film, it, 1) }
            check("watch Show/4/72") { if (it) watch.record(episode, 1) else watch.forget(show) }
            check("followedTeam Harbor FC") { follows.setTeam("Harbor FC", it) }
            check("followedSport Cricket") { follows.setSport(Sport.Cricket, it) }
            check("selectedGroup US") { groups.setSelected(group, it) }
            check("reminder 7/5") { if (it) reminders.add(reminder) else reminders.remove(reminder) }
            assertEquals(listOf("channelView"), noted { library.setChannelView(ChannelView.Tiles) })
            assertEquals(listOf("myListOrder"), noted { watch.setMyListOrder(MyListOrder.Name) })
        }

    @Test
    fun whatIsAlreadySoIsNotAChange() =
        runTest {
            val (profile, source) = start()
            val library = SqlUserLibrary(db, profile, io)
            val stations = listOf(setOf(ChannelKey(source, 1)), setOf(ChannelKey(source, 2)))
            stations.flatten().forEach { library.setFavorite(it, true) }
            val same =
                noted {
                    library.setFavorite(ChannelKey(source, 1), true)
                    library.orderFavorites(stations)
                    library.setChannelView(ChannelView.List)
                    sources.rename(source, "S")
                    profiles.update(profiles.profiles().first().single())
                }
            assertEquals(emptyList(), same)
            assertEquals(listOf("favorite 2", "favorite 1"), noted { library.orderFavorites(stations.reversed()) })
        }

    @Test
    fun editingAProfileNotesOnlyWhatIsDifferent() =
        runTest {
            val (_, source) = start()
            val other = sources.create("T")
            val profile = profiles.profiles().first().single()
            val uid = db.profileQueries.uid(profile.id.value).executeAsOne()
            assertEquals(listOf("profile $uid"), noted { profiles.update(profile.copy(name = "Q")) })
            assertEquals(
                listOf("profileSource"),
                noted { profiles.update(profile.copy(name = "Q", sources = setOf(source, other))) },
            )
            assertEquals(
                listOf("-profileSource"),
                noted { profiles.update(profile.copy(name = "Q", sources = setOf(other))) },
            )
            assertEquals(
                setOf(other),
                profiles
                    .profiles()
                    .first()
                    .single()
                    .sources,
            )
        }

    @Test
    fun wrongPinsAreThisDevicesOwnButThePinIsNot() =
        runTest {
            val (profile, _) = start()
            val pins = SqlPinStore(db, io)
            val pin = HashedPin(byteArrayOf(1), byteArrayOf(2))
            assertEquals(listOf("lock"), noted { pins.setLock(profile, pin, kids = true) })
            assertEquals(emptyList(), noted { pins.setTries(profile, PinTries(3, 9)) })
        }

    @Test
    fun whatIsDroppedForItsAgeIsNotDeletedElsewhere() =
        runTest {
            val (profile, source) = start()
            val library = SqlUserLibrary(db, profile, io)
            val reminders = SqlReminderStore(db, profile, io)
            (1L..203L).forEach { library.markWatched(ChannelKey(source, it), it) }
            assertEquals((4L..203L).map { "recent $it" }, changes(), "nothing is left of the oldest")
            startOver()
            reminders.add(Reminder(ChannelKey(source, 1), "Harbor", "Early", 1, 2))
            reminders.add(Reminder(ChannelKey(source, 1), "Harbor", "Late", 8, 9))
            reminders.removeEnded(5)
            assertEquals(listOf("reminder 1/8"), changes())
        }

    @Test
    fun aProfileOrSourceThatIsRemovedLeavesOneNoteOfItself() =
        runTest {
            val (profile, source) = start()
            val shared = db.profileQueries.uid(profile.value).executeAsOne()
            SqlUserLibrary(db, profile, io).setFavorite(ChannelKey(source, 7), true)
            profiles.remove(profile)
            assertEquals(listOf("-profile $shared"), changes())

            startOver()
            val other = profiles.create("Q", ProfileColor.Sky, setOf(source))
            SqlUserLibrary(db, other, io).setFavorite(ChannelKey(source, 7), true)
            val uid =
                db.catalogQueries
                    .sourceUids()
                    .executeAsList()
                    .single()
                    .uid
            sources.remove(source)
            assertEquals("-source $uid", changes().last())
            assertEquals(1, changes().count { "profile" !in it }, "nothing it held is left")
        }

    @Test
    fun theLastChangeIsTheLatestEvenAfterOneFromAClockThatIsAhead() =
        runTest {
            val (profile, source) = start()
            val library = SqlUserLibrary(db, profile, io)
            library.setFavorite(ChannelKey(source, 7), true)
            assertTrue(texts("SELECT at FROM change").single().toLong() > 1_700_000_000_000, "in milliseconds")
            val ahead = 9_000_000_000_000
            driver.execute(null, "UPDATE change SET at = $ahead", 0)
            library.setFavorite(ChannelKey(source, 7), false)
            assertEquals(listOf("${ahead + 1}"), texts("SELECT at FROM change"))
        }

    @Test
    fun loadingChannelsNotesNothing() =
        runTest {
            val (_, source) = start()
            val channels = listOf(CatalogChannel(1, listOf("10"), "Harbor", stream = StreamSpec("1")))
            SqlCatalogWriter(db, io).replace(source, listOf(CatalogCategory("10", "US| News", "US")), channels, 5)
            assertEquals(emptyList(), changes())
        }

    /** A choice added to profiles later, and forgotten here, would silently never reach another device. */
    @Test
    fun everyTableOfAProfileNotesItsChanges() {
        val tables =
            texts(
                "SELECT m.name FROM sqlite_master m JOIN pragma_table_info(m.name) c " +
                    "WHERE m.type = 'table' AND c.name = 'profileId' AND m.name != 'change' ORDER BY m.name",
            )
        val triggers = texts("SELECT name FROM sqlite_master WHERE type = 'trigger'")
        assertEquals(10, tables.size)
        assertEquals(emptyList(), tables.flatMap { listOf("${it}Added", "${it}Removed") } - triggers.toSet())
    }
}
