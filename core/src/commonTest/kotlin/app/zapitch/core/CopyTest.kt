package app.zapitch.core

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

/** All that a device holds, on another one, as whole apps. */
class CopyTest {
    private val down = mutableSetOf<String>()

    private val tv = TestDevice(down)
    private val mac = TestDevice(down)

    @AfterTest
    fun close() = listOf(tv, mac).forEach { it.close() }

    /** Gives the sources whose channels couldn't be loaded. */
    private suspend fun copy(): List<String> {
        val copied = assertNotNull(CopyText.copy(CopyText.of(tv.core.gatherCopy())))
        return mac.core.restoreProfiles(copied, copied.profiles)
    }

    @Test
    fun everythingAProfileChoseArrivesUnderTheOtherDevicesOwnNumbers() =
        runTest {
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

            assertEquals(emptyList(), copy())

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
            assertEquals(listOf("one.example", "two.example"), mac.sources().map { it.name })
            assertEquals(
                setOf(account("one.example"), account("two.example")),
                mac.vault.accounts.values
                    .toSet(),
            )
            val one = mac.sources().first { it.name == "one.example" }.id
            assertEquals(listOf("http://g/b.xml", "http://g/a.xml"), mac.guides.of(one))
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

            copy()

            val here = mac.sources().last().id
            val services = mac.core.servicesFor(mac.profiles().last().id)
            val filmHere = film.copy(key = film.key.copy(source = here))
            val showHere = show.copy(key = show.key.copy(source = here))
            assertNotEquals(source, here, "each device numbers its own")
            assertEquals(listOf(showHere, filmHere), services.watch.myList().first())
            assertEquals(MyListOrder.Name, services.watch.myListOrder().first())
            assertEquals(
                listOf(episode.copy(playable = PlayableKey(showHere.key, 72), watchedAtEpochMillis = 4)),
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

            copy()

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
            assertEquals(listOf("two.example"), copy())
            assertEquals(2, mac.sources().size)
        }

    @Test
    fun aSourceWhoseLoginIsGoneIsLeftOut() =
        runTest {
            tv.add("one.example")
            tv.add("two.example", tv.profiles().single())
            tv.vault.remove(tv.sources()[1].id)
            copy()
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
