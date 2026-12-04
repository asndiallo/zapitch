package app.zapitch.presentation

import app.zapitch.domain.model.LockedAction
import app.zapitch.domain.model.PinChange
import app.zapitch.domain.model.PinCheck
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.ProfileId
import app.zapitch.presentation.app.ActiveProfile
import app.zapitch.presentation.app.AppState
import app.zapitch.presentation.app.AppViewModel
import app.zapitch.presentation.lock.LockGate
import app.zapitch.presentation.lock.PinPrompt
import app.zapitch.presentation.profile.NewPinStep
import app.zapitch.presentation.profile.ProfileEditorViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class ProfileLockTest : ViewModelTest() {
    private val world = FakeWorld()

    private fun profile(id: ProfileId) =
        world.profiles.all.value
            .first { it.id == id }

    /** On the test's scheduler, so advancing time runs it, unlike work in the background scope. */
    private fun TestScope.prompt(profile: Profile) =
        PinPrompt(
            profile,
            world.checkPin,
            world.recoverPin,
            world.clock,
            CoroutineScope(StandardTestDispatcher(testScheduler)),
        )

    private fun PinPrompt.type(pin: String) = pin.forEach { digit(it.digitToInt()) }

    private fun editor(id: ProfileId?) = ProfileEditorViewModel(id, world.profiles, world.sources, world.changePin)

    private suspend fun signIn() = world.addSource(testAccount, "S", profile = null, firstProfileName = "Me")

    @Test
    fun aProfileWithAPinAsksForItBeforeWatching() =
        test {
            signIn()
            val me =
                world.profiles.all.value
                    .single()
                    .id
            val kid = world.profiles.create("Kid", ProfileColor.Sky, emptySet())
            world.changePin(me, PinChange.Set("1234"), kids = false)
            val app = AppViewModel(world.profiles, ActiveProfile())
            advanceUntilIdle()
            assertIs<AppState.PickProfile>(app.state.value)

            app.select(me)
            advanceUntilIdle()
            assertEquals(AppState.Unlock(profile(me), canCancel = true), app.state.value)
            app.cancelUnlock()
            advanceUntilIdle()
            assertIs<AppState.PickProfile>(app.state.value)

            app.select(me)
            app.unlocked(me)
            advanceUntilIdle()
            assertEquals(me, assertIs<AppState.Watching>(app.state.value).profile.id)

            // Leaving goes back to the picker, not straight into the same profile.
            app.switchProfile()
            advanceUntilIdle()
            assertIs<AppState.PickProfile>(app.state.value)
            app.select(kid)
            advanceUntilIdle()
            assertEquals(kid, assertIs<AppState.Watching>(app.state.value).profile.id)
        }

    @Test
    fun theOnlyProfileAsksForItsPinAtLaunchWithNoWayBack() =
        test {
            signIn()
            val me =
                world.profiles.all.value
                    .single()
                    .id
            world.changePin(me, PinChange.Set("1234"), kids = false)
            val app = AppViewModel(world.profiles, ActiveProfile())
            advanceUntilIdle()
            assertEquals(AppState.Unlock(profile(me), canCancel = false), app.state.value)
            app.unlocked(me)
            advanceUntilIdle()
            assertIs<AppState.Watching>(app.state.value)
        }

    @Test
    fun aKidsProfileIsEnteredFreely() =
        test {
            signIn()
            val kid = world.profiles.create("Kid", ProfileColor.Sky, emptySet())
            world.changePin(kid, PinChange.Set("1234"), kids = true)
            val app = AppViewModel(world.profiles, ActiveProfile())
            app.select(kid)
            advanceUntilIdle()
            assertEquals(kid, assertIs<AppState.Watching>(app.state.value).profile.id)
        }

    @Test
    fun theRightPinUnlocksAndWrongOnesCountDown() =
        test {
            signIn()
            val me =
                world.profiles.all.value
                    .single()
                    .id
            world.changePin(me, PinChange.Set("1234"), kids = false)
            val prompt = prompt(profile(me))
            advanceUntilIdle()
            assertTrue(prompt.state.value.canRecover)
            prompt.type("12")
            assertEquals(2, prompt.state.value.typed)
            prompt.delete()
            prompt.delete()
            prompt.type("9999")
            advanceUntilIdle()
            assertEquals(4, prompt.state.value.triesLeft)
            assertEquals(0, prompt.state.value.typed)
            assertFalse("1" in prompt.state.value.toString() && "9" in prompt.state.value.toString())
            prompt.type("1234")
            advanceUntilIdle()
            assertTrue(prompt.state.value.unlocked)
        }

    @Test
    fun tooManyWrongPinsWaitAndTheWaitOutlivesThePrompt() =
        test {
            signIn()
            val me =
                world.profiles.all.value
                    .single()
                    .id
            world.changePin(me, PinChange.Set("1234"), kids = false)
            val prompt = prompt(profile(me))
            // Only runCurrent while waiting: the fake clock stands still, so the countdown never ends on its own.
            repeat(5) {
                prompt.type("0000")
                runCurrent()
            }
            assertEquals(30L, prompt.state.value.waitSeconds)
            // Typing during the wait does nothing.
            prompt.type("1234")
            runCurrent()
            assertFalse(prompt.state.value.unlocked)

            val again = prompt(profile(me))
            runCurrent()
            assertEquals(30L, again.state.value.waitSeconds)
            world.now += 30_000
            advanceTimeBy(1_001)
            assertNull(again.state.value.waitSeconds)
            again.type("1234")
            advanceUntilIdle()
            assertTrue(again.state.value.unlocked)
        }

    @Test
    fun theProviderPasswordUnlocksAForgottenPin() =
        test {
            signIn()
            val me =
                world.profiles.all.value
                    .single()
                    .id
            world.changePin(me, PinChange.Set("1234"), kids = true)
            val prompt = prompt(profile(me))
            advanceUntilIdle()
            prompt.startRecovery()
            assertTrue(prompt.state.value.recovering)
            prompt.recover("guess")
            advanceUntilIdle()
            assertTrue(prompt.state.value.wrongPassword)
            prompt.recover(testAccount.password)
            advanceUntilIdle()
            assertTrue(prompt.state.value.unlocked)
        }

    @Test
    fun theGateRunsAtOnceOrAfterThePin() {
        val gate = LockGate()
        val me = Profile(ProfileId(1), "Me", ProfileColor.Sky, emptySet())
        val kid = me.copy(id = ProfileId(2), hasPin = true, kids = true)
        var opened = 0
        gate.run(LockedAction.OpenSettings(me)) { opened++ }
        assertEquals(1, opened)
        gate.run(LockedAction.OpenSettings(kid)) { opened++ }
        assertEquals(kid, gate.asking.value)
        gate.cancel()
        assertEquals(1, opened)
        assertNull(gate.asking.value)
        gate.run(LockedAction.Leave(kid)) { opened++ }
        gate.unlocked()
        assertEquals(2, opened)
        assertNull(gate.asking.value)
    }

    @Test
    fun aNewPinIsTypedTwiceAndKidsWaitsForIt() =
        test {
            signIn()
            val editor = editor(null)
            advanceUntilIdle()
            editor.rename("Kid")
            editor.toggleKids()
            runCurrent()
            assertEquals(NewPinStep.Choose, editor.state.value.newPin)
            runCurrent()
            assertFalse(editor.state.value.kids)
            "1234".forEach { editor.pinDigit(it.digitToInt()) }
            runCurrent()
            assertEquals(NewPinStep.Confirm, editor.state.value.newPin)
            "1243".forEach { editor.pinDigit(it.digitToInt()) }
            runCurrent()
            assertEquals(NewPinStep.Retry, editor.state.value.newPin)
            // Saving waits until the PIN is chosen or given up.
            editor.save()
            advanceUntilIdle()
            assertEquals(1, world.profiles.all.value.size)
            "12345".forEach { editor.pinDigit(it.digitToInt()) }
            editor.pinDelete()
            "1234".forEach { editor.pinDigit(it.digitToInt()) }
            advanceUntilIdle()
            runCurrent()
            assertNull(editor.state.value.newPin)
            runCurrent()
            assertTrue(editor.state.value.kids && editor.state.value.hasPin)
            // A kids profile keeps its PIN.
            editor.removePin()
            runCurrent()
            assertTrue(editor.state.value.hasPin)
            editor.save()
            advanceUntilIdle()
            val kid =
                world.profiles.all.value
                    .last()
            assertTrue(kid.kids && kid.hasPin)
            assertEquals(PinCheck.Correct, world.checkPin(kid.id, "1234"))
        }

    @Test
    fun cancellingKidsWithoutAPinLeavesItOffAndAPinCanBeRemoved() =
        test {
            signIn()
            val me =
                world.profiles.all.value
                    .single()
                    .id
            world.changePin(me, PinChange.Set("1234"), kids = false)
            val editor = editor(me)
            advanceUntilIdle()
            runCurrent()
            assertTrue(editor.state.value.hasPin)
            editor.removePin()
            editor.toggleKids()
            runCurrent()
            assertEquals(NewPinStep.Choose, editor.state.value.newPin)
            editor.cancelPin()
            runCurrent()
            assertFalse(editor.state.value.kids)
            editor.save()
            advanceUntilIdle()
            assertFalse(profile(me).hasPin)
            assertNull(world.pins.pin(me))
        }
}
