package app.zapitch.data

import app.cash.sqldelight.db.QueryResult
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.data.sql.SqlCatalogReader
import app.zapitch.data.sql.SqlCatalogWriter
import app.zapitch.data.sql.SqlEventReader
import app.zapitch.data.sql.SqlFollowStore
import app.zapitch.data.sql.SqlGroupSelection
import app.zapitch.data.sql.SqlGuideReader
import app.zapitch.data.sql.SqlGuideWriter
import app.zapitch.data.sql.SqlPinStore
import app.zapitch.data.sql.SqlProfileStore
import app.zapitch.data.sql.SqlRecordingAddresses
import app.zapitch.data.sql.SqlReminderStore
import app.zapitch.data.sql.SqlSourceStore
import app.zapitch.data.sql.SqlUserLibrary
import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogChannel
import app.zapitch.domain.model.CatalogProgramme
import app.zapitch.domain.model.CategoryKey
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.ChannelView
import app.zapitch.domain.model.EventTime
import app.zapitch.domain.model.Follows
import app.zapitch.domain.model.HashedPin
import app.zapitch.domain.model.PinTries
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.Reminder
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Sport
import app.zapitch.domain.model.SportsEvent
import app.zapitch.domain.model.StreamHeaders
import app.zapitch.domain.model.StreamSpec
import app.zapitch.domain.model.TimePrecision
import app.zapitch.domain.model.Variant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SqlStoresTest {
    private val driver =
        memoryDriver()
    private val db = ZapitchDatabase(driver)
    private val io = Dispatchers.Unconfined
    private val sources = SqlSourceStore(db, io)
    private val profiles = SqlProfileStore(db, io, NameOnlyText)
    private val writer = SqlCatalogWriter(db, io)

    private val categories =
        listOf(CatalogCategory("10", "US| SPORTS", "US"), CatalogCategory("20", "UK| FOOTBALL", "UK"))
    private val channels =
        listOf(
            channel(1, "ESPN 100%", "10"),
            channel(2, "Arsenal vs Chelsea", "20"),
            channel(3, "ESPN 1000", "10", "20"),
        )

    private fun channel(
        id: Long,
        name: String,
        vararg categoryIds: String,
    ) = CatalogChannel(id, categoryIds.toList(), name, stream = StreamSpec("ref-$id", StreamHeaders("ua", null)))

    private suspend fun newSource(): SourceId =
        sources.create("S").also { writer.replace(it, categories, channels, atEpochMillis = 5) }

    private suspend fun newProfile(of: Set<SourceId>): ProfileId = profiles.create("P", ProfileColor.Sky, of)

    private fun reader(profile: ProfileId) = SqlCatalogReader(db, profile, io)

    private fun library(profile: ProfileId) = SqlUserLibrary(db, profile, io)

    private fun groups(profile: ProfileId) = SqlGroupSelection(db, profile, io)

    private suspend fun ids(
        profile: ProfileId,
        query: ChannelQuery,
    ) = reader(profile).channels(query).first().map { it.key.id }

    @AfterTest
    fun close() = driver.close()

    @Test
    fun eachProfileKeepsItsOwnChannelView() =
        runTest {
            val source = newSource()
            val one = library(newProfile(setOf(source)))
            val two = library(newProfile(setOf(source)))
            assertEquals(ChannelView.List, one.channelView().first())
            one.setChannelView(ChannelView.Tiles)
            assertEquals(ChannelView.Tiles, one.channelView().first())
            assertEquals(ChannelView.List, two.channelView().first())
        }

    @Test
    fun favoritesKeepTheirOrderAndANewOneComesLast() =
        runTest {
            val source = newSource()
            val profile = newProfile(setOf(source))
            val library = library(profile)
            library.setFavorite(ChannelKey(source, 3), true)
            library.setFavorite(ChannelKey(source, 1), true)
            assertEquals(listOf(3L, 1L), ids(profile, ChannelQuery.Favorites))
            library.orderFavorites(listOf(setOf(ChannelKey(source, 1)), setOf(ChannelKey(source, 3))))
            assertEquals(listOf(1L, 3L), ids(profile, ChannelQuery.Favorites))
            library.setFavorite(ChannelKey(source, 2), true)
            assertEquals(listOf(1L, 3L, 2L), ids(profile, ChannelQuery.Favorites))
            // Another profile's order is its own.
            val other = newProfile(setOf(source))
            library(other).setFavorite(ChannelKey(source, 2), true)
            library(other).setFavorite(ChannelKey(source, 1), true)
            assertEquals(listOf(2L, 1L), ids(other, ChannelQuery.Favorites))
            assertEquals(listOf(1L, 3L, 2L), ids(profile, ChannelQuery.Favorites))
        }

    @Test
    fun keepsProviderOrderHeadersAndSharedChannels() =
        runTest {
            val source = newSource()
            val profile = newProfile(setOf(source))
            assertEquals(listOf(1L, 3L), ids(profile, ChannelQuery.InCategory(CategoryKey(source, "10"))))
            assertEquals(listOf(2L, 3L), ids(profile, ChannelQuery.InCategory(CategoryKey(source, "20"))))
            val stored = reader(profile).channels(ChannelQuery.Search("chelsea")).first().single()
            assertEquals(channels[1].stream, stored.stream)
        }

    @Test
    fun searchMatchesWordsInOrderAndTreatsWildcardsLiterally() =
        runTest {
            val profile = newProfile(setOf(newSource()))
            assertEquals(listOf(2L), ids(profile, ChannelQuery.Search("arsenal  chel")))
            assertEquals(listOf(1L, 3L), ids(profile, ChannelQuery.Search("100%")), "without the mark comes after")
            assertEquals(emptyList(), ids(profile, ChannelQuery.Search("e_p")))
            assertEquals(emptyList(), ids(profile, ChannelQuery.Search("  ")))
        }

    private suspend fun found(
        text: String,
        vararg names: String,
    ): List<String> {
        val source = sources.create("S")
        val listed = names.mapIndexed { index, name -> channel(index + 1L, name, "10") }
        writer.replace(source, categories, listed, atEpochMillis = 5)
        return reader(newProfile(setOf(source))).channels(ChannelQuery.Search(text)).first().map { it.name }
    }

    @Test
    fun aMistypedChannelIsFoundFewestMistakesFirst() =
        runTest {
            val names = arrayOf("AR| BEIN SPORTS 1", "AR| BEIN SPROTS", "FR| BEEN SPORTS", "FR| TF1")
            assertEquals(
                listOf("AR| BEIN SPROTS", "AR| BEIN SPORTS 1", "FR| BEEN SPORTS"),
                found("bein sprots", *names),
            )
        }

    @Test
    fun mistakesAreOnlyLookedForWhenLittleElseIsFound() =
        runTest {
            val meant = (1..6).map { "BE| DAZN 1 ($it)" }
            assertEquals(meant, found("dazn1", *meant.toTypedArray(), "BE| DAZN 2"))
            assertEquals(listOf("BE| DAZN 1", "BE| DAZN 2"), found("dazn1", "BE| DAZN 2", "BE| DAZN 1"))
        }

    @Test
    fun hiddenChannelsAreNotFoundByMistake() =
        runTest {
            val source = newSource()
            val profile = newProfile(setOf(source))
            assertEquals(listOf(2L), ids(profile, ChannelQuery.Search("arsneal")))
            groups(profile).setSelected(groups(profile).groups().first().first { it.name == "US" }, true)
            assertEquals(emptyList(), ids(profile, ChannelQuery.Search("arsneal")))
        }

    @Test
    fun aProfileSeesAllOfItsSourcesAndNoOthers() =
        runTest {
            val first = newSource()
            val second = newSource()
            val both = newProfile(setOf(first, second))
            val one = newProfile(setOf(second))
            val search = ChannelQuery.Search("chelsea")
            assertEquals(
                listOf(first, second),
                reader(both).channels(search).first().map { it.key.source },
            )
            assertEquals(listOf(second), reader(one).channels(search).first().map { it.key.source })
            assertEquals(emptyList(), ids(newProfile(emptySet()), search))
        }

    @Test
    fun programmesAreFoundByTitleOnShownChannelsSoonestFirst() =
        runTest {
            val source = sources.create("S")
            writer.replace(
                source,
                categories,
                listOf(
                    channel(1, "ESPN", "10").copy(guideId = "espn"),
                    channel(2, "ESPN HD", "10").copy(guideId = "espn"),
                    channel(3, "Sky UK", "20").copy(guideId = "sky"),
                ),
                atEpochMillis = 5,
            )
            val guide = SqlGuideWriter(db, io)

            fun on(
                id: String,
                title: String,
                start: Long,
            ) = CatalogProgramme(id, Programme(title, null, start, start + 10))
            guide.begin(source)
            guide.add(
                source,
                listOf(
                    on("espn", "Champions League Final", 30),
                    on("espn", "Champions League Preview", 10),
                    on("espn", "Old Champions", 0),
                    on("sky", "Champions League Live", 20),
                    on("espn", "News", 40),
                ),
            )
            guide.finish(source, 5)
            val profile = newProfile(setOf(source))

            suspend fun found(
                text: String,
                limit: Int = 10,
            ) = bothWays(profile) {
                it.search(text, fromMillis = 10, limit).map { m ->
                    m.programme.title to m.channel.id
                }
            }
            // Over by then, so left out; both of ESPN's qualities show it, and it's the soonest.
            assertEquals(
                listOf(
                    "Champions League Preview" to 1L,
                    "Champions League Preview" to 2L,
                    "Champions League Live" to 3L,
                    "Champions League Final" to 1L,
                    "Champions League Final" to 2L,
                ),
                found("champions league"),
            )
            assertEquals(2, found("league", limit = 2).size)
            assertEquals(emptyList(), found("  "))
            assertEquals(emptyList(), found("champions_"))
            // A hidden country's channels aren't searched.
            val us = groups(profile).groups().first().first { it.name == "US" }
            groups(profile).setSelected(us, true)
            assertEquals(
                listOf("Champions League Preview", "Champions League Final"),
                found("league").map { it.first }.distinct(),
            )
            // Nor are other profiles' sources.
            assertEquals(
                emptyList(),
                SqlGuideReader(db, newProfile(setOf(sources.create("T"))), io).search("league", 0, 10),
            )
        }

    @Test
    fun programmeSearchIgnoresCaseAndAccentsAndForgetsTitlesNoLongerInTheGuide() =
        runTest {
            val source = sources.create("S")
            writer.replace(source, categories, listOf(channel(1, "TF1", "20").copy(guideId = "tf1")), atEpochMillis = 5)
            val guide = SqlGuideWriter(db, io)

            suspend fun load(vararg titles: String) {
                guide.begin(source)
                guide.add(
                    source,
                    titles.mapIndexed { index, title ->
                        CatalogProgramme("tf1", Programme(title, null, 20L + index * 10, 30L + index * 10))
                    },
                )
                guide.finish(source, 5)
            }
            load("Été Indien", "POKÉMON", "Le Journal", "le journal")
            val profile = newProfile(setOf(source))

            suspend fun found(text: String) =
                bothWays(profile) { it.search(text, fromMillis = 10, limit = 10).map { m -> m.programme.title } }
            assertEquals(listOf("Été Indien"), found("ete"))
            assertEquals(listOf("Été Indien"), found("ÉTÉ indien"))
            assertEquals(listOf("POKÉMON"), found("pokemon"))
            assertEquals(listOf("Le Journal", "le journal"), found("JOURNAL"))
            // Words are found in the order typed, with anything between.
            assertEquals(listOf("Le Journal", "le journal"), found("le jou"))
            assertEquals(emptyList(), found("journal le"))
            assertEquals(3L, titlesKept())

            load("Le Journal")
            assertEquals(emptyList(), found("pokemon"))
            assertEquals(1L, titlesKept())
            sources.remove(source)
            assertEquals(0L, titlesKept())
        }

    /** What both ways of searching the guide find, which must be the same: by title, and among the next hours. */
    private suspend fun <T> bothWays(
        profile: ProfileId,
        search: suspend (SqlGuideReader) -> T,
    ): T =
        listOf(SqlGuideReader(db, profile, io), SqlGuideReader(db, profile, io, manyMatches = 0))
            .map { search(it) }
            .distinct()
            .single()

    private fun titlesKept(): Long =
        driver
            .executeQuery(null, "SELECT count(*) FROM programmeTitle", { cursor ->
                cursor.next()
                QueryResult.Value(cursor.getLong(0))
            }, 0)
            .value ?: 0

    @Test
    fun aPinAndKidsAreKeptTogetherAndRemovingTheProfileTakesThem() =
        runTest {
            val pins = SqlPinStore(db, io)
            val profile = newProfile(emptySet())
            assertNull(pins.pin(profile))
            pins.setTries(profile, PinTries(3, 99))
            val pin = HashedPin(byteArrayOf(1, 2), byteArrayOf(3))
            pins.setLock(profile, pin, kids = true)
            assertEquals(pin, pins.pin(profile))
            // A new PIN starts with a clean count.
            assertEquals(PinTries(), pins.tries(profile))
            val stored = profiles.profiles().first().single()
            assertEquals(true, stored.hasPin)
            assertEquals(true, stored.kids)
            // Saving the profile's name keeps its lock.
            profiles.update(stored.copy(name = "Kids", hasPin = false, kids = false))
            assertEquals(stored.copy(name = "Kids"), profiles.profiles().first().single())
            pins.setTries(profile, PinTries(6, 1234))
            assertEquals(PinTries(6, 1234), pins.tries(profile))
            pins.setLock(profile, null, kids = false)
            assertNull(pins.pin(profile))
            profiles.remove(profile)
            assertNull(pins.pin(profile))
        }

    @Test
    fun selectionHidesOtherGroupsOfThatSourceOnly() =
        runTest {
            val first = newSource()
            val second = newSource()
            val profile = newProfile(setOf(first, second))
            val uk = groups(profile).groups().first().first { it.source == first && it.name == "UK" }
            groups(profile).setSelected(uk, true)
            assertEquals(
                listOf(CategoryKey(first, "20"), CategoryKey(second, "10"), CategoryKey(second, "20")),
                reader(profile).visibleCategories().first().map { it.key },
            )
            assertEquals(
                listOf(ChannelKey(second, 1), ChannelKey(first, 3), ChannelKey(second, 3)),
                reader(profile).channels(ChannelQuery.Search("100%")).first().map { it.key },
            )
            groups(profile).clearSelection()
            assertEquals(4, reader(profile).visibleCategories().first().size)
        }

    @Test
    fun profilesDoNotShareFavoritesHistoryOrSelection() =
        runTest {
            val source = newSource()
            val one = newProfile(setOf(source))
            val two = newProfile(setOf(source))
            library(one).setFavorite(ChannelKey(source, 1), true)
            library(one).markWatched(ChannelKey(source, 2), 1)
            groups(one).setSelected(groups(one).groups().first().first(), true)
            assertEquals(listOf(1L), ids(one, ChannelQuery.Favorites))
            assertEquals(emptyList(), ids(two, ChannelQuery.Favorites) + ids(two, ChannelQuery.Recent))
            assertEquals(2, reader(two).visibleCategories().first().size)
        }

    @Test
    fun refreshKeepsChoicesAndOtherSources() =
        runTest {
            val first = newSource()
            val second = newSource()
            val profile = newProfile(setOf(first, second))
            library(profile).setFavorite(ChannelKey(first, 1), true)
            writer.replace(first, categories, channels.take(1), atEpochMillis = 9)
            assertEquals(listOf(1L), ids(profile, ChannelQuery.Favorites))
            assertEquals(1, ids(profile, ChannelQuery.Search("chelsea")).size)
            assertEquals(listOf(9L, 5L), sources.sources().first().map { it.refreshedAtEpochMillis })
        }

    @Test
    fun recentIsNewestFirst() =
        runTest {
            val source = newSource()
            val profile = newProfile(setOf(source))
            listOf(1L to 100L, 2L to 200L, 1L to 300L).forEach { (id, at) ->
                library(profile).markWatched(ChannelKey(source, id), at)
            }
            assertEquals(listOf(1L, 2L), ids(profile, ChannelQuery.Recent))
        }

    @Test
    fun forgettingChannelsLeavesFavoritesAndOtherProfiles() =
        runTest {
            val source = newSource()
            val one = newProfile(setOf(source))
            val two = newProfile(setOf(source))
            listOf(one, two).forEach { profile ->
                listOf(1L, 2L).forEach { library(profile).markWatched(ChannelKey(source, it), it) }
            }
            library(one).setFavorite(ChannelKey(source, 1), true)
            library(one).forgetWatched(setOf(ChannelKey(source, 1)))
            assertEquals(listOf(2L), ids(one, ChannelQuery.Recent))
            library(one).forgetEverythingWatched()
            assertEquals(emptyList(), ids(one, ChannelQuery.Recent))
            assertEquals(listOf(1L), ids(one, ChannelQuery.Favorites))
            assertEquals(listOf(2L, 1L), ids(two, ChannelQuery.Recent))
        }

    @Test
    fun historyKeepsTheNewestChannelsOfEachProfile() =
        runTest {
            val source = newSource()
            val one = newProfile(setOf(source))
            val two = newProfile(setOf(source))
            library(two).markWatched(ChannelKey(source, 1), 1)
            (1L..250L).forEach { library(one).markWatched(ChannelKey(source, it), it) }
            val kept =
                db.profileQueries
                    .recentKeys(one.value)
                    .executeAsList()
            assertEquals((51L..250L).toList(), kept.sorted())
            assertEquals(listOf(1L), ids(two, ChannelQuery.Recent))
        }

    @Test
    fun renamingASourceKeepsWhatIsSavedAboutIt() =
        runTest {
            val source = newSource()
            val profile = newProfile(setOf(source))
            library(profile).setFavorite(ChannelKey(source, 1), true)
            sources.rename(source, "Renamed")
            assertEquals(listOf("Renamed"), sources.sources().first().map { it.name })
            assertEquals(listOf(1L), ids(profile, ChannelQuery.Favorites))
        }

    @Test
    fun updatingAProfileReplacesItsSources() =
        runTest {
            val first = newSource()
            val second = newSource()
            newProfile(setOf(first))
            val profile = profiles.profiles().first().single()
            val changed = profile.copy(name = "New", color = ProfileColor.Teal, sources = setOf(second))
            profiles.update(changed)
            assertEquals(listOf(changed), profiles.profiles().first())
        }

    @Test
    fun removingASourceLeavesNothingOfItBehind() =
        runTest {
            val first = newSource()
            val second = newSource()
            val profile = newProfile(setOf(first, second))
            listOf(first, second).forEach { library(profile).setFavorite(ChannelKey(it, 1), true) }
            sources.remove(first)
            assertEquals(
                setOf(second),
                profiles
                    .profiles()
                    .first()
                    .single()
                    .sources,
            )
            assertEquals(setOf(ChannelKey(second, 1)), library(profile).favorites().first())
            assertEquals(listOf(second), sources.sources().first().map { it.id })
        }

    @Test
    fun recordingAddressesStayOutOfListsAndGoWithTheirSource() =
        runTest {
            val source = sources.create("S")
            val recorded = channel(1, "News", "10").let { it.copy(stream = it.stream.copy(catchUp = "http://s/{utc}")) }
            writer.replace(source, categories, listOf(recorded, channel(2, "Other", "10")), atEpochMillis = 1)
            val addresses = SqlRecordingAddresses(db, io)
            assertEquals("http://s/{utc}", addresses.of(ChannelKey(source, 1)))
            assertEquals(null, addresses.of(ChannelKey(source, 2)))
            val listed = reader(newProfile(setOf(source))).channels(ChannelQuery.Search("news")).first().single()
            assertEquals(null, listed.stream.catchUp)
            writer.replace(source, categories, listOf(channel(1, "News", "10")), atEpochMillis = 2)
            assertEquals(null, addresses.of(ChannelKey(source, 1)))
            writer.replace(source, categories, listOf(recorded), atEpochMillis = 3)
            sources.remove(source)
            assertEquals(null, addresses.of(ChannelKey(source, 1)))
        }

    @Test
    fun removedIdsAreNeverReused() =
        runTest {
            val source = newSource()
            val profile = newProfile(setOf(source))
            sources.remove(source)
            profiles.remove(profile)
            assertEquals(false, newSource() == source)
            assertEquals(false, newProfile(emptySet()) == profile)
        }

    @Test
    fun findsEveryVariantEvenForLongLists() =
        runTest {
            val source = sources.create("S")
            val many =
                (1L..1_500L).map {
                    val variant = Variant("US/STATION ${it / 2}", "HD", it.toInt())
                    channel(it, "Station $it", "10").copy(variant = variant)
                }
            writer.replace(source, categories, many, atEpochMillis = 1)
            val profile = newProfile(setOf(source))
            val listed = reader(profile).channels(ChannelQuery.InCategory(CategoryKey(source, "10"))).first()
            assertEquals(many.map { it.id }.toSet(), reader(profile).variantsOf(listed).map { it.key.id }.toSet())
            assertEquals(
                listOf(2L, 3L),
                reader(profile).variantsOf(listed.filter { it.key.id == 2L }).map { it.key.id },
            )
            assertEquals(many[1].variant, listed[1].variant)
        }

    @Test
    fun remembersOneChosenVariantPerStationAndProfile() =
        runTest {
            val source = sources.create("S")
            val variants = (1L..2L).map { channel(it, "A", "10").copy(variant = Variant("US/A", "HD", 1)) }
            writer.replace(source, categories, variants, atEpochMillis = 1)
            val one = newProfile(setOf(source))
            val two = newProfile(setOf(source))
            reader(one).channels(ChannelQuery.Search("A")).first().forEach { library(one).chooseVariant(it) }
            assertEquals(setOf(ChannelKey(source, 2)), library(one).chosenVariants().first())
            assertEquals(emptySet(), library(two).chosenVariants().first())
            sources.remove(source)
            assertEquals(emptySet(), library(one).chosenVariants().first())
        }

    private fun eventChannel(
        id: Long,
        category: String,
        start: EventTime?,
    ) = channel(id, "A vs B $id", category).copy(event = SportsEvent("A vs B", listOf("A", "B"), Sport.Soccer, start))

    @Test
    fun storesEventsAndShowsOnlyVisibleOnes() =
        runTest {
            val source = sources.create("S")
            val events =
                listOf(
                    eventChannel(1, "10", EventTime(5, TimePrecision.Exact)),
                    eventChannel(2, "20", null),
                    channel(3, "Plain", "10"),
                )
            writer.replace(source, categories, events, atEpochMillis = 1)
            val profile = newProfile(setOf(source))
            val reader = SqlEventReader(db, profile, io)
            assertEquals(events.take(2).map { it.event }, reader.broadcasts().first().map { it.event })
            val uk = groups(profile).groups().first().first { it.name == "UK" }
            groups(profile).setSelected(uk, true)
            assertEquals(listOf(2L), reader.broadcasts().first().map { it.channel.key.id })
            writer.replace(source, categories, channels, atEpochMillis = 2)
            assertEquals(emptyList(), reader.broadcasts().first())
        }

    @Test
    fun exactChannelsKeepTheirOrderAcrossSources() =
        runTest {
            val first = newSource()
            val second = newSource()
            val keys = listOf(ChannelKey(second, 3), ChannelKey(first, 1), ChannelKey(first, 99), ChannelKey(first, 2))
            val found = reader(newProfile(setOf(first, second))).channels(ChannelQuery.Exactly(keys)).first()
            assertEquals(keys.filter { it.id != 99L }, found.map { it.key })
        }

    @Test
    fun followsBelongToOneProfileAndGoWithIt() =
        runTest {
            val one = newProfile(emptySet())
            val follows = SqlFollowStore(db, one, io)
            follows.setTeam("Arsenal", true)
            follows.setSport(Sport.Basketball, true)
            assertEquals(Follows(setOf("Arsenal"), setOf(Sport.Basketball)), follows.follows().first())
            assertEquals(Follows(), SqlFollowStore(db, newProfile(emptySet()), io).follows().first())
            profiles.remove(one)
            assertEquals(Follows(), follows.follows().first())
        }

    @Test
    fun remindersAreSoonestFirstPerProfileAndGoWithTheirProfileOrSource() =
        runTest {
            val source = newSource()
            val other = newSource()
            val me = newProfile(setOf(source, other))
            val you = newProfile(setOf(source))
            val mine = SqlReminderStore(db, me, io)

            fun reminder(
                from: SourceId,
                start: Long,
            ) = Reminder(ChannelKey(from, 7), "News", "At $start", start, start + 100)
            mine.add(reminder(source, 500))
            mine.add(reminder(other, 200))
            mine.add(reminder(source, 500).copy(title = "Renamed"))
            SqlReminderStore(db, you, io).add(reminder(source, 300))
            assertEquals(listOf("At 200", "Renamed"), mine.reminders().first().map { it.title })
            mine.removeEnded(atMillis = 300)
            assertEquals(listOf("Renamed"), mine.reminders().first().map { it.title })
            mine.remove(reminder(source, 500))
            assertEquals(emptyList(), mine.reminders().first())
            mine.add(reminder(source, 900))
            sources.remove(source)
            assertEquals(emptyList(), mine.reminders().first())
            mine.add(reminder(other, 900))
            profiles.remove(me)
            assertEquals(emptyList(), mine.reminders().first())
        }
}
