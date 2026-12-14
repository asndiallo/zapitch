package app.zapitch.core

import app.zapitch.domain.model.DeviceCopy
import app.zapitch.domain.model.PinChange
import app.zapitch.domain.model.PinCheck
import app.zapitch.domain.model.PlaybackSettings
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.ProviderException
import app.zapitch.presentation.backup.RestoreState
import app.zapitch.presentation.backup.RestoreViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Profiles put back from a backup, on whole apps. */
@OptIn(ExperimentalCoroutinesApi::class)
class RestoreTest {
    private val down = mutableSetOf<String>()
    private val old = TestDevice(down)
    private val new = TestDevice(down)

    @AfterTest
    fun close() = listOf(old, new).forEach { it.close() }

    private suspend fun TestDevice.backup(): DeviceCopy = assertNotNull(CopyText.copy(CopyText.of(core.gatherCopy())))

    private suspend fun TestDevice.star(
        profile: Profile,
        name: String,
        starred: Boolean = true,
    ) = core.servicesFor(profile.id).library.setFavorite(search(profile, name).single().key, starred)

    private suspend fun TestDevice.profile(name: String) = profiles().single { it.name == name }

    /** Me on one.example and Kid on two.example. */
    private suspend fun twoProfiles() {
        old.add("one.example")
        val me = old.profile("Me")
        old.add("two.example", me)
        val (one, two) = old.sources().map { it.id }
        old.core.profiles.update(me.copy(sources = setOf(one)))
        old.star(me, "Harbor of one")
        val kid = old.core.profiles.create("Kid", ProfileColor.Coral, setOf(two))
        old.core.changePin(kid, PinChange.Set("1234"), kids = true)
        old.star(old.profile("Kid"), "Capital of two")
    }

    @Test
    fun everythingComesBackOnANewDevice() =
        runTest {
            twoProfiles()
            old.core.playbackSettings.update(PlaybackSettings(autoplayNext = false))
            val backup = old.backup()

            assertEquals(emptyList(), new.core.restoreProfiles(backup, backup.profiles))

            assertEquals(listOf("Me", "Kid"), new.profiles().map { it.name })
            assertEquals(listOf("Harbor of one.example"), new.favorites(new.profile("Me")))
            assertEquals(listOf("Capital of two.example"), new.favorites(new.profile("Kid")))
            assertEquals(PinCheck.Correct, new.core.checkPin(new.profile("Kid").id, "1234"))
            assertEquals(old.ids(), new.ids())
            assertEquals(false, new.core.playbackSettings.settings.value.autoplayNext)
        }

    @Test
    fun oneProfileComesWithOnlyItsSourceAndLeavesTheRestAlone() =
        runTest {
            twoProfiles()
            new.add("three.example")
            new.star(new.profile("Me"), "Harbor")
            new.core.playbackSettings.update(PlaybackSettings(autoplayNext = true))
            old.core.playbackSettings.update(PlaybackSettings(autoplayNext = false))
            val backup = old.backup()

            new.core.restoreProfiles(backup, backup.profiles.filter { it.name == "Kid" })

            assertEquals(listOf("Me", "Kid"), new.profiles().map { it.name })
            assertEquals(listOf("three.example", "two.example"), new.sources().map { it.name })
            assertEquals(listOf("Harbor of three.example"), new.favorites(new.profile("Me")))
            assertEquals(true, new.core.playbackSettings.settings.value.autoplayNext, "someone here chose that")
        }

    @Test
    fun aProfileThatIsStillHereGoesBackInItsPlace() =
        runTest {
            twoProfiles()
            val backup = old.backup()
            val me = old.profile("Me")
            old.star(me, "Harbor of one", starred = false)
            old.star(me, "Capital of one")
            old.core.profiles.update(me.copy(name = "Renamed"))
            val sources = old.sources()
            old.driver.execute(null, "DELETE FROM change", 0)
            down += listOf("one.example", "two.example")

            assertEquals(emptyList(), old.core.restoreProfiles(backup, backup.profiles.filter { it.name == "Me" }))

            assertEquals(me, old.profile("Me"), "with the number it had, so who watches with it stays")
            assertEquals(listOf("Harbor of one.example"), old.favorites(me))
            assertEquals(sources, old.sources(), "channels that are here aren't loaded again")
            val noted = old.rows("SELECT kind || deleted FROM change WHERE kind IN ('profile', 'favorite') ORDER BY id")
            assertEquals(listOf("favorite1", "favorite0", "profile0"), noted, "other devices learn of it")
        }

    @Test
    fun restoringNeverOpensAProfileThatWasLockedSince() =
        runTest {
            old.add("one.example")
            val backup = old.backup()
            val me = old.profile("Me")
            old.core.changePin(me.id, PinChange.Set("1234"), kids = false)
            old.core.restoreProfiles(backup, backup.profiles)
            assertTrue(old.profile("Me").hasPin)
            assertEquals(PinCheck.Correct, old.core.checkPin(me.id, "1234"))
        }

    @Test
    fun aSourceThatMovedSinceKeepsItsNewAddress() =
        runTest {
            old.add("one.example")
            val backup = old.backup()
            val source = old.sources().single().id
            old.core.editSource.move(source, "http://moved.example/list.m3u")
            old.core.restoreProfiles(backup, backup.profiles)
            assertEquals(source, old.sources().single().id)
            assertEquals(account("moved.example"), old.vault.accounts[source])
        }

    @Test
    fun aSourceSignedInToAgainIsNotAddedTwice() =
        runTest {
            twoProfiles()
            new.add("one.example")
            val backup = old.backup()
            new.core.restoreProfiles(backup, backup.profiles)
            assertEquals(listOf("one.example", "two.example"), new.sources().map { it.name })
        }

    @Test
    fun whenNothingCanBeLoadedNothingChanges() =
        runTest {
            twoProfiles()
            val backup = old.backup()
            new.add("three.example")
            down += listOf("one.example", "two.example")
            val before = new.profiles() to new.sources()
            assertFailsWith<ProviderException> { new.core.restoreProfiles(backup, backup.profiles) }
            assertEquals(before, new.profiles() to new.sources())
            assertEquals(1, new.vault.accounts.size)

            down -= "one.example"
            assertEquals(listOf("two.example"), new.core.restoreProfiles(backup, backup.profiles))
            assertEquals(3, new.profiles().size, "one provider being down doesn't lose the rest")
        }

    @Test
    fun aSourceMovedToAnothersOldAddressIsStillItself() =
        runTest {
            twoProfiles()
            val backup = old.backup()
            val (one, two) = old.sources().map { it.id }
            old.core.removeSource(one)
            old.core.editSource.move(two, "http://one.example/list.m3u")
            old.core.restoreProfiles(backup, backup.profiles)

            val uids = old.rows("SELECT uid FROM source")
            assertEquals(2, uids.toSet().size, "each has its own id")
            assertEquals(setOf(two), old.profile("Kid").sources)
            assertEquals(1, old.profile("Me").sources.size)
            assertTrue(two !in old.profile("Me").sources)
            assertEquals(listOf("Harbor of one.example"), old.favorites(old.profile("Me")))
        }

    @Test
    fun aProfileIsNeverReplacedByOneThatLacksASource() =
        runTest {
            twoProfiles()
            val two = old.sources().last()
            val login = old.vault.accounts.getValue(two.id)
            old.vault.accounts.remove(two.id)
            val content = old.core.gatherBackup()
            old.vault.accounts[two.id] = login
            assertEquals(listOf(two.name), content.leftOut)
            val backup = assertNotNull(CopyText.copy(content.text))
            assertEquals(listOf(two.name), backup.leftOut)

            assertFailsWith<IllegalArgumentException> { old.core.restoreProfiles(backup, backup.profiles) }
            assertEquals(listOf("Capital of two.example"), old.favorites(old.profile("Kid")))

            choosing(old, content.text, watching = null) { viewModel ->
                viewModel.toggle(1)
                val (me, kid) = viewModel.offered().profiles
                assertTrue(me.canBeChosen && !me.incomplete)
                assertTrue(kid.incomplete && !kid.canBeChosen && !kid.chosen)
            }
            // On a new device there's nothing to lose, and the person is told.
            choosing(new, content.text, watching = null) { viewModel ->
                val kid = viewModel.offered().profiles.last()
                assertTrue(kid.incomplete && kid.canBeChosen && kid.chosen)
            }
        }

    @Test
    fun replacingSomeoneElsesLockedProfileNeedsItsPin() =
        runTest {
            twoProfiles()
            val text = CopyText.of(old.core.gatherCopy())
            val (me, kid) = old.profiles()
            choosing(old, text, watching = me.id) { viewModel ->
                assertEquals(listOf(null, kid), viewModel.offered().profiles.map { it.locked })
                assertEquals(listOf(true, false), viewModel.offered().profiles.map { it.chosen })
                viewModel.toggle(1)
                assertEquals(false, viewModel.offered().profiles[1].chosen)
                viewModel.unlock(1)
                assertEquals(true, viewModel.offered().profiles[1].chosen)
                viewModel.toggle(1)
                assertEquals(false, viewModel.offered().profiles[1].chosen, "the PIN is asked once")
            }
            choosing(old, text, watching = kid.id) { viewModel ->
                assertEquals(listOf(null, null), viewModel.offered().profiles.map { it.locked })
            }
        }

    private fun RestoreViewModel.offered() = assertIs<RestoreState.Choosing>(state.value)

    private suspend fun choosing(
        device: TestDevice,
        text: String,
        watching: ProfileId?,
        check: (RestoreViewModel) -> Unit,
    ) {
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            val viewModel = RestoreViewModel(device.core.restoreProfiles, watching, CopyText::copy)
            viewModel.open(text)
            viewModel.state.first { it is RestoreState.Choosing }
            check(viewModel)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun replacingAProfileIsAskedTwiceAndChoosingAgainStartsOver() =
        runTest {
            Dispatchers.setMain(Dispatchers.Unconfined)
            try {
                twoProfiles()
                val text = CopyText.of(old.core.gatherCopy())
                old.core.profiles.remove(old.profile("Kid").id)
                val viewModel = RestoreViewModel(old.core.restoreProfiles, watching = null, CopyText::copy)
                viewModel.open(text)
                val choosing = viewModel.state.first { it is RestoreState.Choosing }
                val offered = assertIs<RestoreState.Choosing>(choosing)
                assertEquals(listOf("Me" to true, "Kid" to false), offered.profiles.map { it.name to it.replaces })

                viewModel.restore()
                assertTrue(assertIs<RestoreState.Choosing>(viewModel.state.value).confirming)
                viewModel.toggle(0)
                assertEquals(false, assertIs<RestoreState.Choosing>(viewModel.state.value).confirming)
                viewModel.restore()
                assertEquals(RestoreState.Done(emptyList()), viewModel.state.first { it is RestoreState.Done })
                assertEquals(listOf("Me", "Kid"), old.profiles().map { it.name })

                viewModel.reset()
                viewModel.open("{")
                assertEquals(RestoreState.Unusable, viewModel.state.first { it != RestoreState.Reading })
            } finally {
                Dispatchers.resetMain()
            }
        }
}
