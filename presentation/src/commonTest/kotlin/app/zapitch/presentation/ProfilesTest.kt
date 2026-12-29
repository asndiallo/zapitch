package app.zapitch.presentation

import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.usecase.EditSource
import app.zapitch.presentation.app.ActiveProfile
import app.zapitch.presentation.app.AppState
import app.zapitch.presentation.app.AppViewModel
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.UiError
import app.zapitch.presentation.profile.ProfileEditorViewModel
import app.zapitch.presentation.source.SourceEditorViewModel
import app.zapitch.presentation.source.SourcesViewModel
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

internal class ProfilesTest : ViewModelTest() {
    private val world = FakeWorld()

    private fun editor(index: Int? = null) =
        ProfileEditorViewModel(
            index?.let {
                world.profiles.all.value[it]
                    .id
            },
            world.profiles,
            world.sources,
            world.changePin,
        )

    private fun sourcesViewModel() = SourcesViewModel(world.sources, world.refresh, world.removeSource)

    private suspend fun signIn() = world.addSource(testAccount, "S", profile = null, firstProfileName = "Me")

    @Test
    fun asksWhoIsWatchingOnlyWithSeveralProfiles() =
        test {
            val app = AppViewModel(world.profiles, ActiveProfile())
            advanceUntilIdle()
            assertEquals(AppState.FirstRun, app.state.value)

            signIn()
            advanceUntilIdle()
            assertEquals(false, assertIs<AppState.Watching>(app.state.value).canSwitch)

            val second = world.profiles.create("Kid", ProfileColor.Sky, emptySet())
            advanceUntilIdle()
            val uninterrupted = assertIs<AppState.Watching>(app.state.value)
            assertEquals("Me" to true, uninterrupted.profile.name to uninterrupted.canSwitch)

            val nextLaunch = AppViewModel(world.profiles, ActiveProfile())
            advanceUntilIdle()
            assertIs<AppState.PickProfile>(nextLaunch.state.value)

            app.select(second)
            advanceUntilIdle()
            assertEquals("Kid", assertIs<AppState.Watching>(app.state.value).profile.name)

            app.switchProfile()
            advanceUntilIdle()
            assertIs<AppState.PickProfile>(app.state.value)
        }

    @Test
    fun removingTheActiveProfileLeavesIt() =
        test {
            val app = AppViewModel(world.profiles, ActiveProfile())
            signIn()
            val second = world.profiles.create("Kid", ProfileColor.Sky, emptySet())
            app.select(second)
            world.profiles.remove(second)
            advanceUntilIdle()
            assertEquals("Me", assertIs<AppState.Watching>(app.state.value).profile.name)
        }

    @Test
    fun newProfilesStartWithEverySourceAndAnUnusedColor() =
        test {
            signIn()
            val editor = editor()
            advanceUntilIdle()
            assertTrue(
                editor.state.value.sources
                    .all { it.selected },
            )
            assertEquals(ProfileColor.Sky, editor.state.value.color)
            editor.save()
            advanceUntilIdle()
            assertEquals(1, world.profiles.all.value.size, "a name is required")
            editor.rename(" Kid ")
            editor.save()
            editor.save()
            advanceUntilIdle()
            assertEquals(
                listOf("Me", "Kid"),
                world.profiles.all.value
                    .map { it.name },
            )
            assertTrue(editor.state.value.finished)
        }

    @Test
    fun editingChangesOnlyThatProfile() =
        test {
            signIn()
            world.profiles.create("Kid", ProfileColor.Teal, emptySet())
            val editor = editor(0)
            advanceUntilIdle()
            editor.nextColor()
            editor.toggle(testSource)
            editor.save()
            advanceUntilIdle()
            val (me, kid) = world.profiles.all.value
            assertEquals(ProfileColor.Sky to emptySet(), me.color to me.sources)
            assertEquals(ProfileColor.Teal, kid.color)
        }

    /** Another device can change the profile, or the sources, while this one shows it. */
    @Test
    fun savingChangesOnlyWhatThePersonDid() =
        test {
            signIn()
            val old = world.sources.create("Old")
            val me =
                world.profiles.all.value
                    .single()
            world.profiles.update(me.copy(sources = setOf(testSource, old)))
            val editor = editor(0)
            advanceUntilIdle()
            editor.nextColor()
            editor.toggle(testSource)
            advanceUntilIdle()

            val new = world.sources.create("New")
            world.sources.remove(old)
            world.profiles.update(me.copy(name = "Us", sources = setOf(testSource, new)))
            advanceUntilIdle()
            assertEquals(
                mapOf(testSource to false, new to true),
                editor.state.value.sources
                    .associate { it.id to it.selected },
            )
            editor.save()
            advanceUntilIdle()

            val saved =
                world.profiles.all.value
                    .single()
            assertEquals(Triple("Us", ProfileColor.Sky, setOf(new)), Triple(saved.name, saved.color, saved.sources))
        }

    @Test
    fun aProfileRemovedElsewhereIsNotSaved() =
        test {
            signIn()
            val editor = editor(0)
            advanceUntilIdle()
            world.profiles.remove(
                world.profiles.all.value
                    .single()
                    .id,
            )
            editor.rename("Us")
            editor.save()
            advanceUntilIdle()
            assertEquals(emptyList(), world.profiles.all.value)
            assertTrue(editor.state.value.finished)
        }

    @Test
    fun removingAProfileAsksFirstAndCanBeCalledOff() =
        test {
            signIn()
            val editor = editor(0)
            advanceUntilIdle()
            editor.requestRemove()
            advanceUntilIdle()
            assertTrue(editor.state.value.removeRequested)
            // Pressing it again only asks again.
            editor.requestRemove()
            editor.cancelRemove()
            advanceUntilIdle()
            assertFalse(editor.state.value.removeRequested)
            assertEquals(1, world.profiles.all.value.size)
            editor.remove()
            advanceUntilIdle()
            assertEquals(0, world.profiles.all.value.size)
        }

    @Test
    fun removingASourceNeedsTwoPressesAndErasesTheLogin() =
        test {
            signIn()
            val viewModel = sourcesViewModel()
            viewModel.requestRemove(testSource)
            advanceUntilIdle()
            assertEquals(testSource, viewModel.state.value.removeRequested)
            viewModel.requestRemove(testSource)
            advanceUntilIdle()
            assertEquals(0, world.sources.all.value.size + world.vault.accounts.size)
        }

    @Test
    fun aRunningRefreshBlocksRemoval() =
        test {
            signIn()
            val viewModel = sourcesViewModel()
            viewModel.refresh(testSource)
            repeat(2) { viewModel.requestRemove(testSource) }
            advanceUntilIdle()
            assertEquals(Operation.Done, viewModel.state.value.operation)
            assertEquals(1, world.sources.all.value.size)
        }

    @Test
    fun refreshReportsFailures() =
        test {
            signIn()
            world.provider.failure = ProviderException.Unreachable()
            val viewModel = sourcesViewModel()
            viewModel.refresh(testSource)
            advanceUntilIdle()
            assertEquals(Operation.Failed(UiError.Unreachable), viewModel.state.value.operation)
        }

    private suspend fun sourceEditor(): SourceEditorViewModel {
        val source = world.sources.create("tv.example")
        world.vault.save(source, testAccount)
        val edit = EditSource(world.provider, world.sources, world.vault, world.refresh)
        return SourceEditorViewModel(source, world.sources, edit, world.guideAddresses) { guidesSaved++ }
    }

    private var guidesSaved = 0

    private fun sourceName() =
        world.sources.all.value
            .single()
            .name

    @Test
    fun aSourceFollowsItsProviderToAnotherAddress() =
        test {
            val viewModel = sourceEditor()
            advanceUntilIdle()
            assertEquals("tv.example" to "http://tv.example", viewModel.state.value.let { it.name to it.address })
            viewModel.readdress("http://new.example")
            viewModel.save()
            viewModel.save()
            advanceUntilIdle()
            assertEquals(Operation.Done, viewModel.state.value.operation)
            assertEquals(
                testAccount.copy(baseUrl = "http://new.example"),
                world.vault.accounts.values
                    .single(),
            )
            assertEquals(1, world.provider.loads)
            // It still had its server's name.
            assertEquals("new.example", sourceName())
        }

    @Test
    fun anAddressThatDoesNotWorkChangesNothing() =
        test {
            val viewModel = sourceEditor()
            advanceUntilIdle()
            world.provider.failure = ProviderException.Unreachable()
            viewModel.rename("Mine")
            viewModel.readdress("http://wrong.example")
            viewModel.save()
            advanceUntilIdle()
            assertEquals(Operation.Failed(UiError.Unreachable), viewModel.state.value.operation)
            assertEquals(
                testAccount,
                world.vault.accounts.values
                    .single(),
            )
            assertEquals("tv.example", sourceName())
            // And it can be tried again.
            world.provider.failure = null
            viewModel.save()
            advanceUntilIdle()
            assertEquals("Mine", sourceName())
        }

    @Test
    fun guidesAreAddedInOrderAndSavedWithTheRest() =
        test {
            val viewModel = sourceEditor()
            advanceUntilIdle()
            assertEquals(true, viewModel.addGuide(" https://guide.example/a.xml.gz "))
            assertEquals(false, viewModel.addGuide("https://guide.example/a.xml.gz"))
            assertEquals(false, viewModel.addGuide("guide.example"))
            assertEquals(true, viewModel.addGuide("http://other.example/b.xml"))
            viewModel.save()
            advanceUntilIdle()
            val source =
                world.sources.all.value
                    .single()
                    .id
            assertEquals(
                listOf("https://guide.example/a.xml.gz", "http://other.example/b.xml"),
                world.guideAddresses.of(source),
            )
            assertEquals(1, guidesSaved)
            assertEquals(false, "guide.example" in viewModel.state.value.toString())
        }

    @Test
    fun aRemovedGuideIsGoneOnceSavedAndNothingDownloadsWhenNothingChanged() =
        test {
            val source = world.sources.create("tv.example")
            world.vault.save(source, testAccount)
            world.guideAddresses.save(source, listOf("http://a.example", "http://b.example"))
            val viewModel =
                SourceEditorViewModel(
                    source,
                    world.sources,
                    EditSource(world.provider, world.sources, world.vault, world.refresh),
                    world.guideAddresses,
                ) { guidesSaved++ }
            advanceUntilIdle()
            assertEquals(listOf("http://a.example", "http://b.example"), viewModel.state.value.guides)
            viewModel.rename("Mine")
            viewModel.save()
            advanceUntilIdle()
            assertEquals(0, guidesSaved)
            val again =
                SourceEditorViewModel(
                    source,
                    world.sources,
                    EditSource(world.provider, world.sources, world.vault, world.refresh),
                    world.guideAddresses,
                ) { guidesSaved++ }
            advanceUntilIdle()
            again.removeGuide("http://a.example")
            again.save()
            advanceUntilIdle()
            assertEquals(listOf("http://b.example"), world.guideAddresses.of(source))
            assertEquals(1, guidesSaved)
        }

    @Test
    fun removingASourceForgetsItsGuides() =
        test {
            val source = world.sources.create("tv.example")
            world.guideAddresses.save(source, listOf("http://a.example"))
            world.removeSource(source)
            assertEquals(emptyList(), world.guideAddresses.of(source))
        }

    @Test
    fun renamingAsksNothingOfTheProvider() =
        test {
            val viewModel = sourceEditor()
            advanceUntilIdle()
            world.provider.failure = ProviderException.Unreachable()
            viewModel.rename("  Living room ")
            viewModel.save()
            advanceUntilIdle()
            assertEquals("Living room", sourceName())
            assertEquals(0, world.provider.loads)
            assertEquals(false, "tv.example" in viewModel.state.value.toString())
        }

    @Test
    fun aSourceWhoseLoginIsUnreadableCanOnlyBeRenamed() =
        test {
            val viewModel = sourceEditor()
            world.vault.accounts.clear()
            advanceUntilIdle()
            val fresh =
                SourceEditorViewModel(
                    world.sources.all.value
                        .single()
                        .id,
                    world.sources,
                    EditSource(world.provider, world.sources, world.vault, world.refresh),
                    world.guideAddresses,
                ) {}
            advanceUntilIdle()
            assertEquals(null, fresh.state.value.address)
            fresh.rename("Mine")
            fresh.save()
            advanceUntilIdle()
            assertEquals("Mine", sourceName())
            assertEquals(true, viewModel.state.value.loaded)
        }
}
