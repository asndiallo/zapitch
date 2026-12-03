package app.zapitch.presentation

import app.zapitch.domain.model.Buffering
import app.zapitch.domain.model.PictureFit
import app.zapitch.domain.model.StreamFormat
import app.zapitch.presentation.groups.GroupsViewModel
import app.zapitch.presentation.settings.SettingsViewModel
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals

internal class SettingsTest : ViewModelTest() {
    @Test
    fun optionsCycle() =
        test {
            val viewModel = SettingsViewModel(FakeSettings())
            val seen =
                List(3) {
                    viewModel.nextBuffering()
                    viewModel.playback.value.buffering
                }
            assertEquals(listOf(Buffering.Balanced, Buffering.Stable, Buffering.Fast), seen)
            viewModel.nextFormat()
            assertEquals(StreamFormat.Hls, viewModel.playback.value.format)
        }

    @Test
    fun theWholePictureShowsUntilAskedToFillOrStretch() =
        test {
            val viewModel = SettingsViewModel(FakeSettings())
            val seen =
                List(4) {
                    viewModel.playback.value.picture
                        .also { viewModel.nextPicture() }
                }
            assertEquals(listOf(PictureFit.Whole, PictureFit.Fill, PictureFit.Stretch, PictureFit.Whole), seen)
        }

    @Test
    fun theFrameRateIsOnlyMatchedWhenAskedTo() =
        test {
            val viewModel = SettingsViewModel(FakeSettings())
            assertEquals(false, viewModel.playback.value.matchFrameRate)
            viewModel.toggleMatchFrameRate()
            assertEquals(true, viewModel.playback.value.matchFrameRate)
        }

    @Test
    fun autoplayIsOnUntilTurnedOff() =
        test {
            val viewModel = SettingsViewModel(FakeSettings())
            assertEquals(true, viewModel.playback.value.autoplayNext)
            viewModel.toggleAutoplayNext()
            assertEquals(false, viewModel.playback.value.autoplayNext)
        }

    @Test
    fun groupsToggleAndReset() =
        test {
            val sources = FakeSources().apply { create("My TV") }
            val viewModel = GroupsViewModel(FakeGroups(), sources)
            advanceUntilIdle()
            val section = viewModel.sections.value.single()
            assertEquals("My TV", section.sourceName)

            fun selected() =
                viewModel.sections.value
                    .single()
                    .groups
                    .filter { it.selected }
                    .map { it.name }
            viewModel.toggle(section.groups.first())
            advanceUntilIdle()
            assertEquals(listOf("US"), selected())
            viewModel.showAll()
            advanceUntilIdle()
            assertEquals(emptyList(), selected())
        }
}
