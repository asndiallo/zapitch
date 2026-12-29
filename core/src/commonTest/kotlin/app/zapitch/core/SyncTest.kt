package app.zapitch.core

import app.zapitch.data.sql.SqlCatalogWriter
import app.zapitch.data.sql.SqlGuideWriter
import app.zapitch.data.sql.SqlTitleWriter
import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogProgramme
import app.zapitch.domain.model.CatalogTitle
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelView
import app.zapitch.domain.model.ContinueItem
import app.zapitch.domain.model.MyListOrder
import app.zapitch.domain.model.PinChange
import app.zapitch.domain.model.PinCheck
import app.zapitch.domain.model.PlayableKey
import app.zapitch.domain.model.PlaybackSettings
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.Reminder
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleCategoryKey
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/** Whole apps kept the same, with what one tells another as the text it would send. */
class SyncTest {
    private val down = mutableSetOf<String>()
    private val tv = TestDevice(down)
    private val mac = TestDevice(down)
    private val bedroom = TestDevice(down)

    @AfterTest
    fun close() = listOf(tv, mac, bedroom).forEach { it.close() }

    /** Gives how many choices were sent. */
    private suspend fun tell(
        from: TestDevice,
        to: TestDevice,
    ): Int {
        val said = assertNotNull(from.core.syncTalk.reply(to.core.syncTalk.start())).text
        assertNotNull(to.core.syncTalk.reply(said))
        val changes = assertNotNull(assertNotNull(SyncText.message(said)).changes)
        to.core.refreshSources.all(to.sources().map { it.id }.toSet())
        return changes.profiles.sumOf { profile -> profile.changes.count { it.item.isNotEmpty() } }
    }

    private suspend fun sync(
        one: TestDevice = tv,
        other: TestDevice = mac,
    ) {
        tell(one, other)
        tell(other, one)
    }

    private suspend fun TestDevice.profile(name: String) = profiles().single { it.name == name }

    private suspend fun TestDevice.star(
        name: String,
        starred: Boolean = true,
        profile: String = "Me",
    ) = profile(profile).let {
        core.servicesFor(it.id).library.setFavorite(search(it, name).single().key, starred)
    }

    private suspend fun TestDevice.stars(profile: String = "Me") = favorites(profile(profile)).toSet()

    private fun TestDevice.act(sql: String) = driver.execute(null, sql, 0)

    /** All that's the same on every device, by the names they share. */
    private fun TestDevice.content(): List<String> {
        val source = "(SELECT uid FROM source WHERE id = t.sourceId)"
        val mine = "(SELECT name || uid FROM profile WHERE id = t.profileId)"
        return rows(
            "SELECT uid || name || color || ifnull(hex(pinHash), '') || kids || channelView || myListOrder FROM profile ORDER BY 1",
        ) +
            rows("SELECT uid || name FROM source ORDER BY 1") +
            rows("SELECT $mine || $source FROM profileSource t ORDER BY 1") +
            rows("SELECT $mine || $source || name FROM selectedGroup t ORDER BY 1") +
            rows("SELECT $mine || $source || channelId || position FROM favorite t ORDER BY 1") +
            rows("SELECT $mine || $source || channelId || watchedAt FROM recent t ORDER BY 1") +
            rows("SELECT $mine || $source || stem || channelId FROM chosenVariant t ORDER BY 1") +
            rows("SELECT $mine || name FROM followedTeam t ORDER BY 1") +
            rows("SELECT $mine || sport FROM followedSport t ORDER BY 1") +
            rows("SELECT $mine || $source || channelId || startAt || title FROM reminder t ORDER BY 1") +
            rows(
                "SELECT $mine || $source || kind || titleId || episodeId || position || watchedAt FROM watch t ORDER BY 1",
            ) +
            rows("SELECT $mine || $source || kind || titleId || name || addedAt FROM myList t ORDER BY 1")
    }

    private fun assertSame(vararg devices: TestDevice) =
        devices.drop(1).forEach { assertEquals(devices.first().content(), it.content()) }

    @Test
    fun anEmptyDeviceGetsEverything() =
        runTest {
            tv.add("one.example")
            tv.star("Harbor")
            tv.core.changePin(tv.profile("Me").id, PinChange.Set("1234"), kids = false)
            tv.core.guideAddresses.save(tv.sources().single().id, listOf("http://guide.example/x"))
            tv.core.playbackSettings.update(PlaybackSettings(autoplayNext = false))
            waitForNote(tv)

            sync()

            assertSame(tv, mac)
            assertEquals(setOf("Harbor of one.example"), mac.stars())
            assertEquals(PinCheck.Correct, mac.core.checkPin(mac.profile("Me").id, "1234"))
            assertEquals(
                listOf(account("one.example")),
                mac.vault.accounts.values
                    .toList(),
            )
            assertEquals(listOf("http://guide.example/x"), mac.guides.of(mac.sources().single().id))
            assertEquals(false, mac.core.playbackSettings.settings.value.autoplayNext)
        }

    /** Its note is written once the database has time for it. */
    private suspend fun waitForNote(device: TestDevice) {
        while (device.rows("SELECT id FROM change WHERE kind = 'preferences'").isEmpty()) {
            kotlinx.coroutines.yield()
        }
    }

    @Test
    fun devicesSetUpOnTheirOwnBecomeOne() =
        runTest {
            tv.add("one.example")
            mac.add("one.example")
            tv.star("Harbor")
            mac.star("Capital")
            mac.core.profiles.create("Kid", ProfileColor.Coral, setOf(mac.sources().single().id))

            sync()

            assertSame(tv, mac)
            assertEquals(listOf("Me", "Kid"), tv.profiles().map { it.name })
            assertEquals(1, tv.sources().size)
            assertEquals(setOf("Harbor of one.example", "Capital of one.example"), tv.stars())
        }

    @Test
    fun changesOnBothSidesMeetAndOnlyTheyAreSent() =
        runTest {
            tv.add("one.example")
            tv.star("Harbor")
            sync()
            sync()
            assertEquals(0, tell(tv, mac), "nothing new")
            assertEquals(0, tell(mac, tv), "nothing comes back")

            tv.star("Capital")
            mac.star("Harbor", starred = false)
            val services = mac.core.servicesFor(mac.profile("Me").id)
            services.follows.setTeam("Harbor FC", true)
            services.library.setChannelView(ChannelView.Tiles)
            services.watch.setMyListOrder(MyListOrder.Name)
            val film = Title(TitleKey(mac.sources().single().id, TitleKind.Movie, 3), "Glass Meadow", extension = "mkv")
            services.watch.setInMyList(film, true, 5)
            assertEquals(1, tell(tv, mac))
            tell(mac, tv)

            assertSame(tv, mac)
            assertEquals(setOf("Capital of one.example"), tv.stars())
            val there = tv.core.servicesFor(tv.profile("Me").id)
            assertEquals(
                setOf("Harbor FC"),
                there.follows
                    .follows()
                    .first()
                    .teams,
            )
            assertEquals(
                "mkv",
                there.watch
                    .myList()
                    .first()
                    .single()
                    .extension,
                "playable before its list is loaded",
            )
        }

    @Test
    fun theLatestChangeWinsWhicheverDeviceSpeaksFirst() =
        runTest {
            for (first in listOf(tv to mac, mac to tv)) {
                if (tv.sources().isEmpty()) tv.add("one.example")
                tv.star("Harbor")
                sync()
                tv.star("Harbor", starred = false)
                mac.star("Harbor", starred = false)
                mac.star("Harbor")
                tv.act("UPDATE change SET at = 9000000000000 WHERE kind = 'favorite'")
                mac.act("UPDATE change SET at = 9000000000001 WHERE kind = 'favorite'")
                sync(first.first, first.second)
                assertSame(tv, mac)
                assertEquals(setOf("Harbor of one.example"), tv.stars())
                // After a clock that was ahead, what's done next still counts.
                tv.star("Harbor", starred = false)
                sync(first.first, first.second)
                assertEquals(emptySet(), mac.stars())
            }
        }

    @Test
    fun pairingNeverRemovesAProfileOrASource() =
        runTest {
            tv.add("one.example")
            tv.add("two.example", tv.profile("Me"))
            tv.star("Harbor of one")
            sync()
            // As after a copy: the same ones, but devices that don't know each other yet.
            listOf(tv, mac).forEach { it.act("DELETE FROM heard") }
            mac.core.profiles.remove(mac.profile("Me").id)
            mac.core.removeSource(mac.sources().first().id)

            sync(mac, tv)

            assertSame(tv, mac)
            assertEquals(2, tv.sources().size)
            assertEquals(setOf("Harbor of one.example"), mac.stars())
            sync()
            assertEquals(1, tv.profiles().size, "nor later")
        }

    @Test
    fun whatIsRemovedGoesEverywhereEvenIfItWasUsedSince() =
        runTest {
            tv.add("one.example")
            tv.add("two.example", tv.profile("Me"))
            tv.core.profiles.create("Kid", ProfileColor.Coral, tv.sources().map { it.id }.toSet())
            sync()
            tv.core.profiles.remove(tv.profile("Kid").id)
            tv.core.removeSource(tv.sources().first { it.name == "two.example" }.id)
            mac.star("Harbor of one", profile = "Kid")
            mac.core.profiles.update(mac.profile("Kid").copy(name = "Teen"))

            sync()

            assertSame(tv, mac)
            assertEquals(listOf("Me"), mac.profiles().map { it.name })
            assertEquals(listOf("one.example"), mac.sources().map { it.name })
            assertEquals(
                listOf(account("one.example")),
                mac.vault.accounts.values
                    .toList(),
                "nor its login",
            )
        }

    @Test
    fun aThirdDeviceHearsThroughTheSecond() =
        runTest {
            tv.add("one.example")
            sync()
            sync(tv, bedroom)
            mac.star("Harbor")
            sync()
            sync(tv, bedroom)
            assertEquals(setOf("Harbor of one.example"), bedroom.stars())
            mac.core.profiles.create("Kid", ProfileColor.Coral, emptySet())
            sync()
            sync(tv, bedroom)
            mac.core.profiles.remove(mac.profile("Kid").id)
            sync()
            sync(tv, bedroom)
            assertSame(tv, mac, bedroom)
            assertEquals(1, bedroom.profiles().size)
        }

    /** The TV settles on another name with the third, and the Mac, which only knows the first, has renamed it since. */
    @Test
    fun namesSettledWithAnotherDeviceAreStillKnown() =
        runTest {
            tv.add("one.example")
            bedroom.add("one.example")
            listOf("profile", "source").forEach {
                tv.act("UPDATE $it SET uid = 'bbb-$it'")
                bedroom.act("UPDATE $it SET uid = 'aaa-$it'")
            }
            sync()
            mac.core.profiles.update(mac.profile("Me").copy(name = "Renamed"))
            mac.core.vault.save(mac.sources().single().id, account("moved.example"))
            sync(tv, bedroom)
            assertEquals(listOf("aaa-profile", "aaa-source"), tv.ids())

            sync()
            sync(tv, bedroom)

            assertSame(tv, mac, bedroom)
            assertEquals(listOf("Renamed"), bedroom.profiles().map { it.name })
            assertEquals(
                listOf(account("moved.example")),
                bedroom.vault.accounts.values
                    .toList(),
            )
        }

    /** Someone may be watching as the one that goes: they must not go on as the one that comes, past its PIN. */
    @Test
    fun whatIsNewNeverTakesTheNumberOfWhatWentAway() =
        runTest {
            tv.add("one.example")
            tv.add("two.example", tv.profile("Me"))
            tv.core.profiles.create("Kid", ProfileColor.Coral, tv.sources().map { it.id }.toSet())
            sync()
            val numbers = mac.profiles().map { it.id.value } + mac.sources().map { it.id.value }
            val kid = mac.profile("Kid").id
            val two = mac.sources().last().id

            tv.core.profiles.remove(tv.profile("Kid").id)
            tv.core.removeSource(tv.sources().last().id)
            tv.add("three.example", tv.profile("Me"))
            tv.core.profiles.create("Guest", ProfileColor.Sky, tv.sources().map { it.id }.toSet())
            sync()

            assertEquals(4, numbers.size)
            assertEquals(listOf("Me", "Guest"), mac.profiles().map { it.name })
            assertTrue(mac.profiles().none { it.id == kid })
            assertEquals(2, mac.sources().size)
            assertTrue(mac.sources().none { it.id == two })
            assertSame(tv, mac)
        }

    /** A player that's closing, or a download at work, when another device removes what it's for. */
    @Test
    fun whatComesLateForWhatIsGoneIsNotKept() =
        runTest {
            tv.add("one.example")
            tv.add("two.example", tv.profile("Me"))
            tv.core.profiles.create("Kid", ProfileColor.Coral, tv.sources().map { it.id }.toSet())
            sync()
            val kid = mac.profile("Kid")
            val me = mac.profile("Me")
            val two = mac.sources().last().id
            val harbor = mac.search(me, "Harbor of two").single().key
            val film = TitleKey(two, TitleKind.Movie, 7)

            tv.core.profiles.remove(tv.profile("Kid").id)
            tv.core.removeSource(tv.sources().last().id)
            sync()
            for (profile in listOf(kid, me)) {
                val services = mac.core.servicesFor(profile.id)
                services.library.markWatched(harbor, 2_000_000)
                val halfway = Progress(600_000, 1_200_000)
                services.watch.record(
                    ContinueItem(PlayableKey(film), "Glass Meadow", null, progress = halfway),
                    2_000_000,
                )
            }
            val categories = listOf(CatalogCategory("1", "News", "US"))
            SqlCatalogWriter(mac.db, Dispatchers.Default).replace(two, categories, emptyList(), 2_000_000)
            with(SqlTitleWriter(mac.db, Dispatchers.Default)) {
                replaceCategories(two, TitleKind.Movie, categories, 2_000_000)
                replaceTitles(TitleCategoryKey(two, TitleKind.Movie, "1"), emptyList(), 2_000_000, 0)
                addTitles(two, TitleKind.Movie, listOf(CatalogTitle(7, listOf("1"), "Glass Meadow")), 0)
                markComplete(two, TitleKind.Movie, 2_000_000)
            }
            with(SqlGuideWriter(mac.db, Dispatchers.Default)) {
                begin(two)
                add(two, listOf(CatalogProgramme("harbor", Programme("Evening Report", null, 1, 2))))
                finish(two, 2_000_000)
            }

            val tables =
                mac.rows(
                    "SELECT m.name FROM sqlite_master m JOIN pragma_table_info(m.name) c " +
                        "WHERE m.type = 'table' AND c.name = 'sourceId' AND m.name != 'change'",
                )
            assertTrue(tables.size > 10)
            val orphans =
                tables.filter { mac.rows("SELECT 1 FROM $it WHERE sourceId NOT IN (SELECT id FROM source)").any() }
            assertEquals(emptyList(), orphans)
            listOf("recent", "watch").forEach {
                assertEquals(emptyList(), mac.rows("SELECT 1 FROM $it WHERE profileId NOT IN (SELECT id FROM profile)"))
            }
            sync()
            assertSame(tv, mac)
        }

    @Test
    fun whatChangesHereIsToldApartFromWhatDoesNot() =
        runTest {
            tv.add("one.example")
            val seen = Channel<Long>(Channel.UNLIMITED)
            val watching =
                launch(Dispatchers.Default) {
                    tv.core.syncTalk
                        .changes()
                        .collect(seen::send)
                }
            val first = seen.receive()
            tv.star("Harbor")
            assertTrue(seen.receive() > first)
            tv.core.refreshSources.all(tv.sources().map { it.id }.toSet())
            withContext(Dispatchers.Default) { delay(200) }
            assertTrue(seen.tryReceive().isFailure, "new channels are nothing to tell")
            watching.cancelAndJoin()
        }

    @Test
    fun twoHereThatAreOneElsewhereBecomeOne() =
        runTest {
            tv.add("one.example")
            tv.act("UPDATE profile SET uid = 'aaa-profile'")
            tv.act("UPDATE source SET uid = 'aaa-source'")
            sync()
            mac.add("two.example")
            val two = mac.sources().last().id
            mac.core.profiles.create("Two", ProfileColor.Coral, setOf(two))
            mac.act("UPDATE profile SET uid = 'bbb-profile' WHERE name = 'Two'")
            mac.act("UPDATE source SET uid = 'bbb-source' WHERE id = ${two.value}")
            mac.star("Harbor")
            mac.star("Capital of two", profile = "Two")
            mac.core
                .servicesFor(mac.profile("Two").id)
                .follows
                .setTeam("Harbor FC", true)
            // As when a Keychain refuses: the login that's left is the one that must stay, also on the TV.
            mac.vault.accounts.remove(mac.sources().first().id)
            tv.vault.accounts.clear()
            listOf("profile", "source").forEach { tv.act("INSERT INTO formerUid VALUES ('bbb-$it', 'aaa-$it')") }

            sync()
            sync()

            assertSame(tv, mac)
            assertEquals(listOf("aaa-profile", "aaa-source"), mac.ids())
            assertEquals(
                listOf(account("two.example")),
                mac.vault.accounts.values
                    .toList(),
            )
            assertEquals(
                listOf(account("two.example")),
                tv.vault.accounts.values
                    .toList(),
            )
            val follows = tv.core.servicesFor(tv.profiles().single().id).follows
            assertEquals(setOf("Harbor FC"), follows.follows().first().teams)
            assertEquals(2, tv.rows("SELECT channelId FROM favorite").size, "what was chosen from either")
        }

    @Test
    fun aSourceWhoseLoginCannotBeReadIsAskedForAgain() =
        runTest {
            tv.add("one.example")
            val source = tv.sources().single().id
            tv.star("Harbor")
            val login = assertNotNull(tv.vault.accounts.remove(source))
            tell(tv, mac)
            assertEquals(emptyList(), mac.sources())
            tv.vault.accounts[source] = login

            assertTrue(talk() <= 4)
            mac.core.refreshSources.all(mac.sources().map { it.id }.toSet())

            assertSame(tv, mac)
            assertEquals(setOf("Harbor of one.example"), mac.stars())
        }

    @Test
    fun aProfileRestoredAfterItWasRemovedComesBackEverywhere() =
        runTest {
            tv.add("one.example")
            tv.star("Harbor")
            sync()
            val backup = assertNotNull(CopyText.copy(CopyText.of(tv.core.gatherCopy())))
            tv.core.profiles.create("Other", ProfileColor.Coral, emptySet())
            tv.core.profiles.remove(tv.profile("Me").id)
            sync()
            assertEquals(listOf("Other"), mac.profiles().map { it.name })

            mac.core.restoreProfiles(backup, backup.profiles)
            sync()

            assertSame(tv, mac)
            assertEquals(setOf("Harbor of one.example"), tv.stars())
        }

    /** What it had: its favorites, history, list, PIN and countries. */
    private suspend fun TestDevice.fill() {
        add("one.example")
        star("Harbor")
        val me = profile("Me").id
        val film =
            Title(TitleKey(sources().first().id, TitleKind.Movie, 5), "Glass Meadow", null, 2001, 7.5, "HD", "mkv")
        val services = core.servicesFor(me)
        services.watch.setInMyList(film, true, 5)
        services.watch.record(
            ContinueItem(PlayableKey(film.key), film.name, null, progress = Progress(600_000, 6_000_000)),
            9,
        )
        core.changePin(me, PinChange.Set("1234"), kids = false)
        core.profiles.create("Kid", ProfileColor.Coral, emptySet())
    }

    @Test
    fun aRemovedProfileIsBroughtBackWholeOnEveryDevice() =
        runTest {
            tv.fill()
            sync()
            val before = tv.content()
            tv.core.profiles.remove(tv.profile("Me").id)
            sync()
            assertEquals(listOf("Kid"), mac.profiles().map { it.name })

            // Either device can do it: the one that only heard of it kept it too.
            val kept =
                mac.core.removedProfiles
                    .all()
                    .first()
                    .single()
            assertEquals("Me", kept.name)
            assertTrue(mac.core.removedProfiles.bringBack(kept.id))
            sync()

            assertEquals(before, mac.content())
            assertSame(tv, mac)
            assertEquals(PinCheck.Correct, tv.core.checkPin(tv.profile("Me").id, "1234"))
            assertEquals(
                emptyList(),
                listOf(tv, mac).flatMap {
                    it.core.removedProfiles
                        .all()
                        .first()
                },
            )
        }

    @Test
    fun oneBroughtBackElsewhereIsNotReplacedByWhatWasKept() =
        runTest {
            tv.fill()
            sync()
            tv.core.profiles.remove(tv.profile("Me").id)
            sync()
            val id =
                tv.core.removedProfiles
                    .all()
                    .first()
                    .single()
                    .id
            mac.core.removedProfiles.bringBack(id)
            mac.star("Harbor", starred = false)
            sync()
            // As if it was pressed before the list caught up.
            assertTrue(tv.core.removedProfiles.bringBack(id))
            assertEquals(emptySet(), tv.stars())
        }

    @Test
    fun aProfileComesBackWithoutASourceThatIsGone() =
        runTest {
            tv.fill()
            tv.add("two.example", tv.profile("Me"))
            tv.core.profiles.remove(tv.profile("Me").id)
            tv.core.removeSource(tv.sources().first { it.name == "one.example" }.id)
            val removed = tv.core.removedProfiles
            removed.bringBack(
                removed
                    .all()
                    .first()
                    .single()
                    .id,
            )
            assertEquals(tv.sources().map { it.id }.toSet(), tv.profile("Me").sources)
            assertEquals(emptySet(), tv.stars())
        }

    @Test
    fun aLongHistoryIsReadBackInPiecesAndAnOldRemovalIsForgotten() =
        runTest {
            tv.fill()
            val me = tv.profile("Me")
            val source = tv.sources().first().id
            tv.act(
                "WITH RECURSIVE n(i) AS (SELECT 100 UNION ALL SELECT i + 1 FROM n WHERE i < 1599) " +
                    "INSERT INTO watch SELECT ${me.id.value}, ${source.value}, 'Movie', i, 0, 'Zoë ' || i || " +
                    "hex(zeroblob(200)), NULL, NULL, NULL, 40000, 100000, i FROM n",
            )
            val before = tv.content()
            tv.core.profiles.remove(me.id)
            val removed = tv.core.removedProfiles
            val kept = removed.all().first().single()
            removed.bringBack(kept.id)
            assertEquals(before, tv.content())

            tv.core.profiles.remove(tv.profile("Me").id)
            val at =
                removed
                    .all()
                    .first()
                    .single()
                    .removedAtEpochMillis
            removed.forgetBefore(at)
            assertEquals(1, removed.all().first().size)
            removed.forgetBefore(at + 1)
            assertEquals(emptyList(), removed.all().first())
        }

    @Test
    fun aLockedProfileStaysLockedWhenTwoBecomeOne() =
        runTest {
            tv.add("one.example")
            mac.add("one.example")
            mac.core.changePin(mac.profile("Me").id, PinChange.Set("1234"), kids = false)
            mac.act("DELETE FROM change")
            sync()
            assertSame(tv, mac)
            assertEquals(PinCheck.Correct, tv.core.checkPin(tv.profile("Me").id, "1234"))
        }

    /** Whatever is done in whatever order, once each device has heard the others they're the same. */
    @Test
    fun anyOrderEndsTheSame() =
        runTest(timeout = 5.minutes) {
            repeat(ROUNDS) { seed ->
                val random = Random(seed)
                val devices = List(3) { TestDevice(down) }
                try {
                    // Some pairs start from one, some were set up on their own.
                    devices.take(1 + random.nextInt(3)).forEach { it.add("one.example") }
                    repeat(40) {
                        val device = devices.random(random)
                        if (random.nextInt(4) ==
                            0
                        ) {
                            tell(device, (devices - device).random(random))
                        } else {
                            act(device, random)
                        }
                    }
                    // Through the first, as the TV is the one the others find.
                    repeat(4) { devices.drop(1).forEach { sync(devices.first(), it) } }
                    devices.drop(1).forEach { assertEquals(devices.first().content(), it.content(), "seed $seed") }
                    val quiet = devices.drop(1).sumOf { tell(devices.first(), it) + tell(it, devices.first()) }
                    assertEquals(0, quiet, "seed $seed goes on")
                } finally {
                    devices.forEach { it.close() }
                }
            }
        }

    private suspend fun act(
        device: TestDevice,
        random: Random,
    ) {
        val core = device.core
        val profile = device.profiles().randomOrNull(random)
        val source = device.sources().randomOrNull(random)
        val name = "${random.nextInt(3)}"
        when (random.nextInt(14)) {
            0 -> core.profiles.create(name, ProfileColor.entries.random(random), device.sources().map { it.id }.toSet())
            1 -> profile?.let { core.profiles.remove(it.id) }
            2 -> profile?.let { core.profiles.update(it.copy(name = name)) }
            3 -> profile?.let { core.changePin(it.id, PinChange.Set("123$name"), kids = random.nextBoolean()) }
            4 -> source?.let { core.removeSource(it.id) }
            5 -> source?.let { core.sources.rename(it.id, name) }
            6 -> device.add("$name.example", profile)
            7 -> profile?.let { core.profiles.update(it.copy(sources = setOfNotNull(source?.id))) }
            else -> if (profile != null && source != null) choose(core.servicesFor(profile.id), source.id, random)
        }
    }

    private suspend fun choose(
        services: ProfileServices,
        source: SourceId,
        random: Random,
    ) {
        val number = random.nextLong(4)
        val on = random.nextBoolean()
        val channel = ChannelKey(source, number)
        val at = random.nextLong(1_000)
        when (random.nextInt(8)) {
            0 -> services.library.setFavorite(channel, on)
            1 -> services.library.orderFavorites(listOf(setOf(channel), setOf(ChannelKey(source, number + 1))))
            2 -> if (on) services.library.markWatched(channel, at) else services.library.forgetWatched(setOf(channel))
            3 -> services.follows.setTeam("Team $number", on)
            4 -> services.watch.setInMyList(Title(TitleKey(source, TitleKind.Movie, number), "Film $number"), on, at)
            5 -> services.library.setChannelView(ChannelView.entries.random(random))
            6 -> services.watch.setMyListOrder(MyListOrder.entries.random(random))
            else -> services.reminders.add(Reminder(channel, "Harbor", "Report $number", number, number + 1))
        }
    }

    @Test
    fun nothingIsDownloadedWhileMerging() =
        runTest {
            tv.add("one.example")
            val said = assertNotNull(tv.core.syncTalk.reply(mac.core.syncTalk.start())).text
            down += "one.example"
            assertNotNull(mac.core.syncTalk.reply(said))
            assertEquals(listOf(0L), mac.sources().map { it.refreshedAtEpochMillis }, "due, so loaded when it's time")
        }

    /** Each reply is a trip over the network. */
    private suspend fun talk(): Int {
        var said = mac.core.syncTalk.start()
        repeat(9) {
            val heard = assertNotNull(tv.core.syncTalk.reply(said))
            val reply = assertNotNull(mac.core.syncTalk.reply(heard.text))
            if (reply.done) return it + 1
            said = reply.text
        }
        error("They never finish")
    }

    @Test
    fun devicesTalkUntilNeitherHasMoreToTell() =
        runTest {
            tv.add("one.example")
            mac.add("one.example")
            mac.add("two.example", mac.profile("Me"))
            tv.star("Harbor")
            assertTrue(talk() <= 4)
            assertSame(tv, mac)
            assertEquals(1, talk(), "nothing is new")
            tv.core.profiles.create("Kid", ProfileColor.Coral, setOf(tv.sources().first().id))
            mac.core.profiles.create("Guest", ProfileColor.Sky, setOf(mac.sources().first().id))
            assertTrue(talk() <= 3)
            assertSame(tv, mac)
        }

    @Test
    fun channelsAreLoadedAgainWithANewLogin() =
        runTest {
            tv.add("one.example")
            sync()
            assertEquals(listOf(1_000_000L), mac.sources().map { it.refreshedAtEpochMillis })
            mac.act("INSERT INTO guide VALUES (${mac.sources().single().id.value}, 1, 1000000)")
            tv.core.vault.save(tv.sources().single().id, account("two.example"))
            val said = assertNotNull(tv.core.syncTalk.reply(mac.core.syncTalk.start())).text
            assertNotNull(mac.core.syncTalk.reply(said))
            assertEquals(listOf(0L), mac.sources().map { it.refreshedAtEpochMillis })
            assertEquals(listOf("0"), mac.rows("SELECT loadedAt FROM guide"))
        }

    /** One that's being added has none until its channels are here, and one that can't be read never has. */
    @Test
    fun aSourceWithoutALoginHoldsNothingElseBack() =
        runTest {
            tv.add("one.example")
            talk()
            val source = tv.core.sources.create("two.example")
            val me = tv.profile("Me")
            tv.core.profiles.update(me.copy(sources = me.sources + source))
            tv.core.profiles.create("Kid", ProfileColor.Coral, emptySet())

            assertTrue(talk() <= 3)
            assertEquals(1, talk(), "nothing is new")
            assertEquals(listOf("Kid", "Me"), mac.profiles().map { it.name }.sorted())
            assertEquals(1, mac.sources().size)

            tv.core.vault.save(source, account("two.example"))
            assertTrue(talk() <= 4)
            assertSame(tv, mac)
            assertEquals(2, mac.profile("Me").sources.size, "what was chosen before it had one")
        }

    @Test
    fun preferencesOfAnotherDeviceAreNotTakenForAChangeMadeHere() =
        runTest {
            tv.core.playbackSettings.update(PlaybackSettings(autoplayNext = false))
            waitForNote(tv)
            mac.act("CREATE TABLE noted (at INTEGER)")
            mac.act(
                "CREATE TRIGGER noting AFTER INSERT ON change WHEN new.kind = 'preferences' " +
                    "BEGIN INSERT INTO noted VALUES (new.at); END",
            )
            tell(tv, mac)
            withContext(Dispatchers.Default) { delay(200) }
            assertEquals(false, mac.core.playbackSettings.settings.value.autoplayNext)
            assertEquals(1, mac.rows("SELECT at FROM noted").size)
        }

    @Test
    fun aDownloadThatEndsWhileTheNewLoginIsSavedDoesNotCount() =
        runTest {
            tv.add("one.example")
            sync()
            tv.core.vault.save(tv.sources().single().id, account("two.example"))
            mac.vault.whileSaving = { mac.act("UPDATE source SET refreshedAt = 1000000") }
            val said = assertNotNull(tv.core.syncTalk.reply(mac.core.syncTalk.start())).text
            assertNotNull(mac.core.syncTalk.reply(said))
            assertEquals(listOf(0L), mac.sources().map { it.refreshedAtEpochMillis })
        }

    @Test
    fun theGuideIsLoadedAgainWithOtherAddresses() =
        runTest {
            tv.add("one.example")
            sync()
            val source = tv.sources().single().id
            val loadedAt = "SELECT loadedAt FROM guide"
            tv.core.guideAddresses.save(source, listOf("http://guide.example/a"))
            tell(tv, mac)
            assertEquals(listOf("0"), mac.rows(loadedAt), "it never had one")
            mac.act("UPDATE guide SET loadedAt = 1000000")
            tell(tv, mac)
            assertEquals(listOf("1000000"), mac.rows(loadedAt), "nothing is new")
            tv.core.guideAddresses.save(source, listOf("http://guide.example/b"))
            tell(tv, mac)
            assertEquals(listOf("0"), mac.rows(loadedAt))
        }

    /** Meeting gave one of the two another id. */
    @Test
    fun aBackupFromBeforeTheDevicesMetStillKnowsItsProfile() =
        runTest {
            listOf(tv, mac).forEach { it.add("one.example") }
            val backups = listOf(tv, mac).map { assertNotNull(CopyText.copy(CopyText.of(it.core.gatherCopy()))) }
            tv.star("Harbor")
            sync()
            for (backup in backups) {
                val id = assertNotNull(backup.profiles.single().id)
                assertEquals(
                    "Me",
                    tv.core.restoreProfiles
                        .here()[id]
                        ?.name,
                )
                tv.core.restoreProfiles(backup, backup.profiles)
                assertEquals(listOf("Me"), tv.profiles().map { it.name })
                assertEquals(1, tv.sources().size)
                assertEquals(emptySet(), tv.stars(), "as it was then")
            }
            sync()
            assertSame(tv, mac)
        }

    @Test
    fun twoOfABackupThatAreOneNowBothComeBack() =
        runTest {
            listOf(tv, mac).forEach { it.add("one.example") }
            val (one, other) = listOf(tv, mac).map { assertNotNull(CopyText.copy(CopyText.of(it.core.gatherCopy()))) }
            sync()
            val both = one.copy(profiles = one.profiles + other.profiles.map { it.copy(name = "Us") })
            tv.core.restoreProfiles(both, both.profiles)
            assertEquals(listOf("Me", "Us"), tv.profiles().map { it.name }.sorted())
        }

    /** Only the newest are read to be compared, and nothing limits how many there are. */
    @Test
    fun aLongHistoryIsClearedEverywhere() =
        runTest {
            tv.add("one.example")
            sync()
            for (device in listOf(tv, mac)) {
                device.act(
                    "WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 2100) " +
                        "INSERT INTO watch" +
                        "(profileId, sourceId, kind, titleId, episodeId, name, position, duration, watchedAt) " +
                        "SELECT (SELECT id FROM profile), (SELECT id FROM source), 'Movie', i, 0, 'Film', 1, 2, i FROM n",
                )
            }
            tv.core
                .servicesFor(tv.profile("Me").id)
                .watch
                .forgetEverything()
            sync()
            assertEquals(listOf("0"), mac.rows("SELECT count(*) FROM watch"))
        }

    @Test
    fun aMessageThatIsDamagedOrFromAnotherFormatIsNotRead() =
        runTest {
            assertNull(mac.core.syncTalk.reply("{"))
            assertNull(mac.core.syncTalk.reply("""{"format":2,"by":"x","heard":{}}"""))
            assertNotNull(mac.core.syncTalk.reply("""{"format":1,"by":"x","heard":{},"new":1}"""))
        }

    @Test
    fun noLoginShowsInWhatIsLogged() =
        runTest {
            tv.add("one.example")
            val said = assertNotNull(tv.core.syncTalk.reply(mac.core.syncTalk.start())).text
            assertTrue("one.example/" in said)
            assertTrue("one.example/" !in SyncText.message(said)?.changes.toString())
        }

    private companion object {
        const val ROUNDS = 60
    }
}
