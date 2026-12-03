package app.zapitch.domain

import app.zapitch.domain.model.AppRelease
import app.zapitch.domain.model.ReleaseFile
import app.zapitch.domain.model.UpdateException
import app.zapitch.domain.model.VersionName
import app.zapitch.domain.port.ReleaseSource
import app.zapitch.domain.port.UpdatePreferences
import app.zapitch.domain.usecase.CheckForUpdate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class CheckForUpdateTest {
    private val day = 24L * 60 * 60 * 1000
    private var now = 10 * day

    private class Releases : ReleaseSource {
        var latest: AppRelease? = null
        var failing = false
        var asked = 0

        override suspend fun latest(): AppRelease? {
            asked++
            if (failing) throw UpdateException.Unreachable()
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

    private val releases = Releases()
    private val preferences = Preferences()

    private fun release(version: String) =
        AppRelease(
            requireNotNull(VersionName.parse(version)),
            "New things.",
            ReleaseFile("https://example.com/a.apk", 1, "0"),
        )

    private fun check(installed: String? = "0.3.0") =
        CheckForUpdate(releases, preferences, installed?.let(VersionName::parse)) { now }

    @Test
    fun offersOnlyANewerRelease() =
        runTest {
            releases.latest = release("0.3.0")
            assertNull(check().now())
            releases.latest = release("0.4.0")
            assertEquals(release("0.4.0"), check().now())
            assertNull(check("0.5.0").now())
        }

    @Test
    fun aBuildWithoutAVersionIsNeverOffered() =
        runTest {
            releases.latest = release("9.0.0")
            assertNull(check(installed = null).now())
        }

    @Test
    fun checksOnItsOwnOnceADay() =
        runTest {
            releases.latest = release("0.4.0")
            assertEquals(release("0.4.0"), check().ifDue())
            now += day - 1
            assertNull(check().ifDue())
            now += 1
            assertEquals(release("0.4.0"), check().ifDue())
            assertEquals(2, releases.asked)
        }

    @Test
    fun aClockSetBackDoesNotStopChecks() =
        runTest {
            preferences.last = now + day
            releases.latest = release("0.4.0")
            assertEquals(release("0.4.0"), check().ifDue())
        }

    @Test
    fun neverChecksOnItsOwnWhenTurnedOff() =
        runTest {
            preferences.automatic.value = false
            releases.latest = release("0.4.0")
            assertNull(check().ifDue())
            assertEquals(0, releases.asked)
            assertEquals(release("0.4.0"), check().now())
        }

    @Test
    fun anOfflineTvWaitsADayBeforeAskingAgain() =
        runTest {
            releases.failing = true
            assertNull(check().ifDue())
            assertNull(check().ifDue())
            assertEquals(1, releases.asked)
        }

    @Test
    fun aCheckWhenAskedReportsFailures() =
        runTest {
            releases.failing = true
            assertFailsWith<UpdateException.Unreachable> { check().now() }
        }
}
