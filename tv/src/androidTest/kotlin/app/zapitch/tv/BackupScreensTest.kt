package app.zapitch.tv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.zapitch.domain.model.ProfileColor
import app.zapitch.presentation.backup.BackedUpProfile
import app.zapitch.presentation.backup.BackupOffer
import app.zapitch.presentation.backup.MakeBackupState
import app.zapitch.presentation.backup.RestoreState
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.UiError
import app.zapitch.presentation.pairing.PairingState
import app.zapitch.tv.ui.backup.BackupScreen
import app.zapitch.tv.ui.backup.RestoreScreen
import app.zapitch.tv.ui.signin.SignInScreen
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Making and restoring a backup with a remote. */
@RunWith(AndroidJUnit4::class)
class BackupScreensTest : RemoteTest() {
    private val events = mutableListOf<String>()

    private fun profile(
        name: String,
        replaces: Boolean = false,
    ) = BackedUpProfile(name, ProfileColor.Lime, kids = false, replaces = replaces, chosen = true)

    @Test
    fun theCodeIsReadInGroupsAndFocusStaysOnTheButton() {
        var state by mutableStateOf<MakeBackupState>(MakeBackupState.Starting)
        show { BackupScreen(state, onAgain = { events += "again" }, onDone = { events += "done" }) }
        assertFocused("Done")
        state = MakeBackupState.Ready(BackupOffer("http://10.0.0.2:4000/x", "0123456789ABCDEFGHJK"))
        compose.waitForIdle()
        compose.onNodeWithText("0123-4567-89AB-CDEF-GHJK").assertIsDisplayed()
        press(listOf(ok))
        state = MakeBackupState.Expired
        compose.waitForIdle()
        assertFocused("Try again")
        press(listOf(ok))
        assertEquals(listOf("done", "again"), events)
    }

    @Test
    fun restoringIsNeverTheFirstThingAPressReaches() {
        var state by mutableStateOf<RestoreState>(RestoreState.Idle)
        show {
            RestoreScreen(
                PairingState.Off,
                state,
                onNewCode = {},
                onToggle = { index, _ -> events += "toggle $index" },
                onRestore = { events += "restore" },
                onAgain = { events += "again" },
                onDone = { events += "done" },
            )
        }
        assertFocused("Cancel")
        state = RestoreState.Choosing(listOf(profile("Me", replaces = true), profile("Kid")))
        compose.waitForIdle()
        press(listOf(ok, down, ok, down))
        assertFocused("Restore")
        press(listOf(ok))
        state = RestoreState.Choosing(listOf(profile("Me", replaces = true), profile("Kid")), confirming = true)
        compose.waitForIdle()
        assertFocused("Press again to replace")
        assertEquals(listOf("toggle 0", "toggle 1", "restore"), events)

        state = RestoreState.Running
        compose.waitForIdle()
        state = RestoreState.Done(listOf("S"))
        assertFocused("Done")
        state = RestoreState.Failed(UiError.Unreachable)
        assertFocused("Start again")
        press(listOf(ok))
        assertEquals("again", events.last())
    }

    @Test
    fun anExpiredRestoreCodeCanBeRenewed() {
        show {
            RestoreScreen(PairingState.Expired, RestoreState.Idle, { events += "renew" }, { _, _ -> }, {}, {}, {})
        }
        assertFocused("Cancel")
        press(listOf(right, ok))
        assertEquals(listOf("renew"), events)
    }

    @Test
    fun aNewTvOffersToSyncOrRestoreBesideSigningIn() {
        show {
            SignInScreen(
                Operation.Idle,
                PairingState.Off,
                { _, _ -> },
                {},
                onRestore = { events += "restore" },
                onPair = { events += "pair" },
            )
        }
        press(List(4) { down })
        assertFocused("Sign in")
        press(listOf(right, ok, right, ok))
        assertEquals(listOf("pair", "restore"), events)
    }

    @Test
    fun restoringWaitsForASignInAndFocusStays() {
        var operation by mutableStateOf<Operation>(Operation.Idle)
        show { SignInScreen(operation, PairingState.Off, { _, _ -> }, {}, onRestore = { events += "restore" }) }
        press(List(4) { down } + right)
        assertFocused("Restore a backup")
        // As when the details come from a phone.
        operation = Operation.Running
        compose.waitForIdle()
        assertFocused("Restore a backup")
        press(listOf(ok))
        assertEquals(emptyList<String>(), events)
        press(listOf(left))
        assertFocused("Sign in")
    }
}
