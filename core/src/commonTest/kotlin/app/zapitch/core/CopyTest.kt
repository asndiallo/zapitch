package app.zapitch.core

import app.cash.sqldelight.db.QueryResult
import app.zapitch.domain.model.Buffering
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.ChannelView
import app.zapitch.domain.model.ContinueItem
import app.zapitch.domain.model.Follows
import app.zapitch.domain.model.MyListOrder
import app.zapitch.domain.model.PinChange
import app.zapitch.domain.model.PinCheck
import app.zapitch.domain.model.PlayableKey
import app.zapitch.domain.model.PlaybackSettings
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.Reminder
import app.zapitch.domain.model.Sport
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** From one device to another, each a whole [Core] with its own database. */
class CopyTest {
    private val down = mutableSetOf<String>()

    private inner class Device {
        val vault = MemoryVault()
        val guides = MemoryAddresses()
        val driver = memoryDriver()
        val core =
            Core(
                Platform(
                    database = driver,
                    http =
                        HttpClient(
                            MockEngine { request ->
                                val host = request.url.host
                                if (host in down) respond("", HttpStatusCode.BadGateway) else respond(playlist(host))
                            },
                        ),
                    vault = vault,
                    guideAddresses = guides,
                    playbackSettings = FixedSettings(),
                    pinHasher = PlainHasher(),
                    io = Dispatchers.Default,
                    clock = { 1_000_000L },
                ),
            )

        suspend fun add(
            host: String,
            profile: Profile? = null,
        ) = core.addSource(account(host), name = host, profile = profile?.id, firstProfileName = "Me")

        suspend fun profiles() = core.profiles.profiles().first()

        suspend fun sources() = core.sources.sources().first()

        suspend fun search(
            profile: Profile,
            text: String,
        ) = core
            .servicesFor(profile.id)
            .catalog
            .channels(ChannelQuery.Search(text))
            .first()

        suspend fun favorites(profile: Profile) =
            core
                .servicesFor(profile.id)
                .catalog
                .channels(ChannelQuery.Favorites)
                .first()
                .map { it.name }
    }

    private fun account(host: String) = ProviderAccount.M3u("http://$host/list.m3u")

    private fun playlist(host: String) =
        """
        #EXTM3U
        #EXTINF:-1 group-title="US| News",Harbor of $host
        http://$host/1
        #EXTINF:-1 group-title="UK| News",Capital of $host
        http://$host/2
        """.trimIndent()

    private val tv = Device()
    private val mac = Device()

    @AfterTest
    fun close() =
        listOf(tv, mac).forEach {
            it.core.scope.cancel()
            it.driver.close()
        }

    private suspend fun copied() = assertNotNull(CopyText.copy(CopyText.of(tv.core.gatherCopy())))

    @Test
    fun everythingAProfileChoseArrivesUnderTheOtherDevicesOwnNumbers() =
        runTest {
            mac.add("old.example")
            tv.add("one.example")
            val me = tv.profiles().single()
            tv.add("two.example", me)
            val sources = tv.sources().map { it.id }
            tv.guides.save(sources[0], listOf("http://g/b.xml", "http://g/a.xml"))
            val library = tv.core.servicesFor(me.id).library
            val (harbor, capital) = listOf("Harbor of two", "Capital of one").map { tv.search(me, it).single() }
            library.setFavorite(harbor.key, true)
            library.setFavorite(capital.key, true)
            library.markWatched(capital.key, 42)
            library.setChannelView(ChannelView.Tiles)
            val kid = tv.core.profiles.create("Kid", ProfileColor.Coral, setOf(sources[1]))
            tv.core.changePin(kid, PinChange.Set("1234"), kids = true)

            assertEquals(emptyList(), mac.core.useCopy(copied()))

            val (mine, kids) = mac.profiles()
            assertEquals(listOf("Me", "Kid"), listOf(mine.name, kids.name))
            assertEquals(listOf("Harbor of two.example", "Capital of one.example"), mac.favorites(mine))
            assertEquals(
                listOf("Capital of one.example"),
                mac.core
                    .servicesFor(mine.id)
                    .catalog
                    .channels(ChannelQuery.Recent)
                    .first()
                    .map { it.name },
            )
            assertEquals(
                ChannelView.Tiles,
                mac.core
                    .servicesFor(mine.id)
                    .library
                    .channelView()
                    .first(),
            )
            assertTrue(kids.kids && kids.hasPin)
            assertEquals(PinCheck.Correct, mac.core.checkPin(kids.id, "1234"))
            assertEquals(listOf("one.example", "two.example"), mac.sources().map { it.name }, "the old one is gone")
            assertEquals(
                setOf(account("one.example"), account("two.example")),
                mac.vault.accounts.values
                    .toSet(),
            )
            val one = mac.sources().first { it.name == "one.example" }.id
            assertEquals(listOf("http://g/b.xml", "http://g/a.xml"), mac.guides.of(one))
        }

    @Test
    fun copyingAgainKeepsTheSourceAndDropsWhatWasUndone() =
        runTest {
            tv.add("one.example")
            val me = tv.profiles().single()
            val library = tv.core.servicesFor(me.id).library
            val harbor = tv.search(me, "Harbor").single()
            library.setFavorite(harbor.key, true)
            mac.core.useCopy(copied())
            val source = mac.sources().single()
            library.setFavorite(harbor.key, false)
            down += "one.example"

            assertEquals(emptyList(), mac.core.useCopy(copied()), "its channels are still there")

            assertEquals(source.id, mac.sources().single().id)
            assertEquals(emptyList(), mac.favorites(mac.profiles().single()))
            assertEquals(2, mac.search(mac.profiles().single(), "example").size)
        }

    @Test
    fun filmsAndShowsArriveReadyToPlayThoughTheirListsWereNeverLoaded() =
        runTest {
            mac.add("old.example")
            tv.add("one.example")
            val me = tv.profiles().single()
            val source = tv.sources().single().id
            val film = Title(TitleKey(source, TitleKind.Movie, 7), "Glass Meadow", year = 2021, extension = "mkv")
            val show = Title(TitleKey(source, TitleKind.Show, 7), "Winter Signal")
            val watch = tv.core.servicesFor(me.id).watch
            watch.setInMyList(film, kept = true, atEpochMillis = 1)
            watch.setInMyList(show, kept = true, atEpochMillis = 2)
            watch.setMyListOrder(MyListOrder.Name)
            val halfway = Progress(600_000, 1_200_000)
            val episode = ContinueItem(PlayableKey(show.key, 72), show.name, null, 1, 2, halfway)
            watch.record(ContinueItem(PlayableKey(film.key), film.name, null, progress = halfway), 3)
            watch.record(episode, 4)

            mac.core.useCopy(copied())

            val here = mac.sources().single().id
            val services = mac.core.servicesFor(mac.profiles().single().id)
            val filmHere = film.copy(key = film.key.copy(source = here))
            val showHere = show.copy(key = show.key.copy(source = here))
            assertNotEquals(source, here, "each device numbers its own")
            assertEquals(listOf(showHere, filmHere), services.watch.myList().first())
            assertEquals(MyListOrder.Name, services.watch.myListOrder().first())
            assertEquals(
                listOf(episode.copy(playable = PlayableKey(showHere.key, 72))),
                services.watch
                    .history()
                    .first()
                    .take(1),
            )
            assertEquals(halfway, services.watch.progress(PlayableKey(filmHere.key)))
            assertEquals(filmHere, services.titles.find(filmHere.key), "with the file type it's played by")
        }

    @Test
    fun teamsSportsRemindersAndPreferencesArriveToo() =
        runTest {
            mac.add("old.example")
            tv.add("one.example")
            val me = tv.profiles().single()
            val harbor = tv.search(me, "Harbor").single()
            val services = tv.core.servicesFor(me.id)
            services.follows.setTeam("Harbor FC", true)
            services.follows.setSport(Sport.Cricket, true)
            val reminder = Reminder(harbor.key, harbor.name, "Evening Report", 2_000_000, 3_000_000)
            services.reminders.add(reminder)
            tv.core.playbackSettings.update(PlaybackSettings(groupQualities = false, autoplayNext = false))
            mac.core.playbackSettings.update(PlaybackSettings(buffering = Buffering.Stable))

            mac.core.useCopy(copied())

            val mine = mac.core.servicesFor(mac.profiles().single().id)
            val here = mac.sources().single().id
            assertEquals(Follows(setOf("Harbor FC"), setOf(Sport.Cricket)), mine.follows.follows().first())
            assertEquals(
                listOf(reminder.copy(channel = reminder.channel.copy(source = here))),
                mine.reminders.reminders().first(),
            )
            assertEquals(
                PlaybackSettings(buffering = Buffering.Stable, groupQualities = false, autoplayNext = false),
                mac.core.playbackSettings.settings.value,
                "buffering suits each device's network",
            )
        }

    private fun Device.rows(sql: String): List<String> =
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

    private fun Device.ids() = rows("SELECT uid FROM profile ORDER BY id") + rows("SELECT uid FROM source ORDER BY id")

    @Test
    fun bothDevicesCallProfilesAndSourcesTheSameAfterACopy() =
        runTest {
            mac.add("one.example")
            mac.add("old.example", mac.profiles().single())
            tv.add("one.example")
            tv.add("two.example", tv.profiles().single())
            assertEquals(
                3,
                tv
                    .ids()
                    .filter { it.length == 32 }
                    .toSet()
                    .size,
            )

            mac.core.useCopy(copied())

            assertEquals(tv.ids(), mac.ids())
            assertEquals(
                emptyList(),
                mac.rows("SELECT kind FROM change"),
                "what it replaced isn't to be erased elsewhere",
            )
            mac.core.useCopy(copied())
            assertEquals(tv.ids(), mac.ids())
        }

    @Test
    fun aNewLoginOrGuideIsNotedWithoutWhatItIs() =
        runTest {
            tv.add("one.example")
            val source = tv.sources().single().id
            tv.driver.execute(null, "DELETE FROM change", 0)
            tv.core.editSource.move(source, "http://two.example/list.m3u")
            tv.core.guideAddresses.save(source, listOf("http://g/a.xml"))
            assertEquals(
                listOf("0/${source.value}/login//0", "0/${source.value}/guides//0"),
                tv.rows(
                    "SELECT profileId || '/' || sourceId || '/' || kind || '/' || item || '/' || deleted " +
                        "FROM change ORDER BY id",
                ),
            )
        }

    /** A choice added to profiles later, and forgotten here, would silently not be copied. */
    @Test
    fun everyTableOfAProfileIsCopied() =
        runTest {
            val tables =
                tv.rows(
                    "SELECT m.name FROM sqlite_master m JOIN pragma_table_info(m.name) c " +
                        "WHERE m.type = 'table' AND c.name = 'profileId' AND m.name != 'change' ORDER BY m.name",
                )
            assertEquals(
                listOf(
                    "chosenVariant",
                    "favorite",
                    "followedSport",
                    "followedTeam",
                    "myList",
                    "profileSource",
                    "recent",
                    "reminder",
                    "selectedGroup",
                    "watch",
                ),
                tables,
                "copy a new one in SqlProfileCopies, then add it here",
            )
        }

    @Test
    fun aCopyFromBeforeFilmsWereInItIsStillRead() {
        val older =
            """{"format":1,"sources":[],"profiles":[{"name":"Me","color":"Lime","pinHash":null,"pinSalt":null,
            "kids":false,"channelView":"List","sources":[],"groups":[],"favorites":[],"recents":[],"variants":[]}]}"""
        val profile = assertNotNull(CopyText.copy(older)).profiles.single()
        assertEquals(null, profile.id, "it gets one here")
        assertEquals(emptyList(), profile.myList)
        assertEquals(emptyList(), profile.watched)
        assertTrue(profile.follows.isEmpty)
    }

    @Test
    fun oneProviderBeingDownDoesNotLoseTheRest() =
        runTest {
            tv.add("one.example")
            tv.add("two.example", tv.profiles().single())
            down += "two.example"
            assertEquals(listOf("two.example"), mac.core.useCopy(copied()))
            assertEquals(2, mac.sources().size)
        }

    @Test
    fun aSourceThatNeverLoadedIsNamedAgainWhenItStillDoesNot() =
        runTest {
            tv.add("one.example")
            tv.add("two.example", tv.profiles().single())
            down += "two.example"
            mac.core.useCopy(copied())
            assertEquals(listOf("two.example"), mac.core.useCopy(copied()))
            down.clear()
            assertEquals(emptyList(), mac.core.useCopy(copied()))
            assertEquals(2, mac.search(mac.profiles().single(), "two.example").size)
        }

    @Test
    fun aRefusalOnceTheProfilesAreReplacedDoesNotFailTheCopyOrStopTheRest() =
        runTest {
            mac.add("old.example")
            mac.add("older.example", mac.profiles().single())
            val (old, older) = mac.sources().map { it.id }
            mac.vault.refusesRemoving = old
            tv.add("one.example")

            assertEquals(emptyList(), mac.core.useCopy(copied()))

            assertEquals(listOf("old.example", "one.example"), mac.sources().map { it.name })
            assertFalse(older in mac.vault.accounts)
            mac.vault.refusesRemoving = null
            mac.core.useCopy(copied())
            assertEquals(listOf("one.example"), mac.sources().map { it.name }, "the next copy tries again")
        }

    @Test
    fun aFailedCopyLeavesTheDeviceAsItWas() =
        runTest {
            mac.add("old.example")
            val before = mac.profiles()
            tv.add("one.example")
            down += "one.example"
            assertFailsWith<ProviderException> { mac.core.useCopy(copied()) }
            assertEquals(before, mac.profiles())
            assertEquals(listOf("old.example"), mac.sources().map { it.name })
            assertEquals(
                listOf<ProviderAccount>(account("old.example")),
                mac.vault.accounts.values
                    .toList(),
            )
        }

    @Test
    fun aSourceWhoseLoginIsGoneIsLeftOut() =
        runTest {
            tv.add("one.example")
            tv.add("two.example", tv.profiles().single())
            tv.vault.remove(tv.sources()[1].id)
            mac.core.useCopy(copied())
            assertEquals(
                1,
                mac
                    .profiles()
                    .single()
                    .sources.size,
            )
        }

    @Test
    fun damagedNewerOrUnlockedKidsTextIsRefused() =
        runTest {
            tv.add("one.example")
            val text = CopyText.of(tv.core.gatherCopy())
            assertNull(CopyText.copy("{"))
            assertNull(CopyText.copy(text.replace("\"format\":1", "\"format\":2")))
            assertNull(CopyText.copy(text.replace("\"kids\":false", "\"kids\":true")), "a kids profile has a PIN")
            assertNotNull(CopyText.copy(text.replace("\"format\":1", "\"format\":1,\"new\":[]")))
            assertFalse("example" in tv.core.gatherCopy().toString(), "logs never show an address")
        }
}
