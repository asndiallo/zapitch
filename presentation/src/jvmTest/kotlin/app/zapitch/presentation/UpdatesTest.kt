package app.zapitch.presentation

import app.zapitch.domain.model.AppRelease
import app.zapitch.domain.model.ReleaseFile
import app.zapitch.domain.model.UpdateException
import app.zapitch.domain.model.VersionName
import app.zapitch.domain.port.ReleaseSource
import app.zapitch.domain.port.UpdateInstaller
import app.zapitch.domain.port.UpdatePreferences
import app.zapitch.domain.usecase.CheckForUpdate
import app.zapitch.presentation.update.AppUpdates
import app.zapitch.presentation.update.UpdateProblem
import app.zapitch.presentation.update.UpdateStep
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdatesTest {
    private val release =
        AppRelease(VersionName.parse("0.4.0")!!, "New things.", ReleaseFile("https://example.com/a.apk", 1, "0"))

    private class Releases : ReleaseSource {
        var latest: AppRelease? = null
        var failure: UpdateException? = null

        override suspend fun latest(): AppRelease? {
            failure?.let { throw it }
            return latest
        }
    }

    private class Preferences : UpdatePreferences {
        override val automatic = MutableStateFlow(true)
        var last = 0L

        override fun setAutomatic(on: Boolean) {
            automatic.value = on
        }

        override fun lastCheckMillis() = last

        override fun checked(atMillis: Long) {
            last = atMillis
        }
    }

    private class Installer : UpdateInstaller {
        val installed = mutableListOf<AppRelease>()
        var failure: Exception? = null
        var gate: CompletableDeferred<Unit>? = null
        val progress = mutableListOf<Float>()

        override suspend fun install(
            release: AppRelease,
            progress: (Float) -> Unit,
        ) {
            installed += release
            progress(0.5f)
            gate?.await()
            failure?.let { throw it }
            progress(1f)
        }
    }

    private val releases = Releases().apply { latest = release }
    private val preferences = Preferences()
    private val installer = Installer()

    private fun TestScope.updates() =
        AppUpdates(
            CheckForUpdate(releases, preferences, VersionName.parse("0.3.0")) { 100L * 24 * 60 * 60 * 1000 },
            installer,
            preferences,
            backgroundScope,
        )

    @Test
    fun offersANewReleaseOnHome() =
        runTest {
            val updates = updates()
            updates.checkIfDue()
            runCurrent()
            assertEquals(release, updates.state.value.release)
            assertTrue(updates.state.value.offered)
        }

    @Test
    fun laterPutsTheOfferAwayButAboutStillHasIt() =
        runTest {
            val updates = updates()
            updates.checkIfDue()
            runCurrent()
            updates.later()
            assertFalse(updates.state.value.offered)
            assertEquals(release, updates.state.value.release)
        }

    @Test
    fun aCheckWhenAskedSaysWhenThereIsNothingNew() =
        runTest {
            releases.latest = null
            val updates = updates()
            updates.checkNow()
            runCurrent()
            assertEquals(UpdateStep.UpToDate, updates.state.value.step)
            assertFalse(updates.state.value.offered)
        }

    @Test
    fun aCheckWhenAskedSaysWhyItFailed() =
        runTest {
            releases.failure = UpdateException.Unreachable()
            val updates = updates()
            updates.checkNow()
            runCurrent()
            assertEquals(UpdateStep.Failed(UpdateProblem.Unreachable), updates.state.value.step)
        }

    @Test
    fun anAutomaticCheckThatFailsSaysNothing() =
        runTest {
            releases.failure = UpdateException.Unreachable()
            val updates = updates()
            updates.checkIfDue()
            runCurrent()
            assertEquals(UpdateStep.Idle, updates.state.value.step)
            assertNull(updates.state.value.release)
        }

    @Test
    fun installsShowingProgressThenTheConfirmation() =
        runTest {
            installer.gate = CompletableDeferred()
            val updates = updates()
            updates.checkNow()
            runCurrent()
            updates.install()
            runCurrent()
            assertEquals(UpdateStep.Downloading(0.5f), updates.state.value.step)
            // A second press while it downloads doesn't start another.
            updates.install()
            installer.gate!!.complete(Unit)
            runCurrent()
            assertEquals(listOf(release), installer.installed)
            assertEquals(UpdateStep.Idle, updates.state.value.step)
        }

    @Test
    fun laterStopsADownload() =
        runTest {
            installer.gate = CompletableDeferred()
            val updates = updates()
            updates.checkIfDue()
            runCurrent()
            updates.install()
            runCurrent()
            updates.later()
            installer.gate!!.complete(Unit)
            runCurrent()
            assertEquals(UpdateStep.Idle, updates.state.value.step)
            assertFalse(updates.state.value.offered)
        }

    @Test
    fun saysWhyAnInstallFailed() =
        runTest {
            val updates = updates()
            updates.checkNow()
            runCurrent()
            mapOf(
                UpdateException.Corrupt() to UpdateStep.Failed(UpdateProblem.Corrupt),
                UpdateException.SignedByOther() to UpdateStep.Failed(UpdateProblem.SignedByOther),
                UpdateException.NotAllowed() to UpdateStep.Failed(UpdateProblem.NotAllowed),
                UpdateException.Declined() to UpdateStep.Idle,
                IllegalStateException("odd") to UpdateStep.Failed(UpdateProblem.Failed),
            ).forEach { (failure, step) ->
                installer.failure = failure
                updates.install()
                runCurrent()
                assertEquals(step, updates.state.value.step, failure.toString())
            }
        }

    @Test
    fun theSettingTurnsAutomaticChecksOff() =
        runTest {
            val updates = updates()
            updates.toggleAutomatic()
            runCurrent()
            assertFalse(updates.state.value.automatic)
            updates.checkIfDue()
            runCurrent()
            assertNull(updates.state.value.release)
        }
}
