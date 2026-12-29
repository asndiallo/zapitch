package app.zapitch.domain

import app.zapitch.domain.model.HashedPin
import app.zapitch.domain.model.LockedAction
import app.zapitch.domain.model.PinChange
import app.zapitch.domain.model.PinCheck
import app.zapitch.domain.model.PinTries
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.PinHasher
import app.zapitch.domain.port.PinStore
import app.zapitch.domain.usecase.ChangePin
import app.zapitch.domain.usecase.CheckPin
import app.zapitch.domain.usecase.ProfileLock
import app.zapitch.domain.usecase.RecoverPin
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProfileLockTest {
    private val me = ProfileId(1)
    private val plain = Profile(me, "Me", ProfileColor.Sky, emptySet())
    private val locked = plain.copy(id = ProfileId(2), hasPin = true)
    private val kids = plain.copy(id = ProfileId(3), hasPin = true, kids = true)

    @Test
    fun aPinIsAskedToEnterAProfileButNotAKidsOne() {
        assertNull(ProfileLock.pinNeeded(LockedAction.Enter(plain)))
        assertEquals(locked, ProfileLock.pinNeeded(LockedAction.Enter(locked)))
        assertNull(ProfileLock.pinNeeded(LockedAction.Enter(kids)))
    }

    @Test
    fun onlyAKidsProfileAsksToLeaveOrOpenSettings() {
        listOf(plain, locked).forEach {
            assertNull(ProfileLock.pinNeeded(LockedAction.Leave(it)))
            assertNull(ProfileLock.pinNeeded(LockedAction.OpenSettings(it)))
        }
        assertEquals(kids, ProfileLock.pinNeeded(LockedAction.Leave(kids)))
        assertEquals(kids, ProfileLock.pinNeeded(LockedAction.OpenSettings(kids)))
    }

    @Test
    fun editingAnotherProfileWithAPinAsksForItsPin() {
        assertEquals(locked, ProfileLock.pinNeeded(LockedAction.Edit(locked, from = me)))
        assertEquals(kids, ProfileLock.pinNeeded(LockedAction.Edit(kids, from = me)))
        assertNull(ProfileLock.pinNeeded(LockedAction.Edit(locked, from = locked.id)))
        assertNull(ProfileLock.pinNeeded(LockedAction.Edit(plain, from = locked.id)))
    }

    @Test
    fun removingAProfileWithAPinAsksForItEvenWhileWatchingAsIt() {
        assertEquals(locked, ProfileLock.pinNeeded(LockedAction.Remove(locked)))
        assertEquals(kids, ProfileLock.pinNeeded(LockedAction.Remove(kids)))
        assertNull(ProfileLock.pinNeeded(LockedAction.Remove(plain)))
    }

    private class Store : PinStore {
        var pin: HashedPin? = null
        var kids = false
        var tries = PinTries()

        override suspend fun pin(profile: ProfileId) = pin

        override suspend fun setLock(
            profile: ProfileId,
            pin: HashedPin?,
            kids: Boolean,
        ) {
            this.pin = pin
            this.kids = kids
            tries = PinTries()
        }

        override suspend fun tries(profile: ProfileId) = tries

        override suspend fun setTries(
            profile: ProfileId,
            tries: PinTries,
        ) {
            this.tries = tries
        }
    }

    /** Not a real hash: the rules don't depend on which one is used. */
    private object Reversing : PinHasher {
        override fun newSalt() = byteArrayOf(7)

        override fun hash(
            pin: String,
            salt: ByteArray,
        ) = (pin.reversed().encodeToByteArray() + salt)
    }

    private val store = Store()
    private var now = 1_000_000L
    private val check = CheckPin(store, Reversing) { now }
    private val change = ChangePin(store, Reversing)

    @Test
    fun thePinIsKeptHashedAndChecked() =
        runTest {
            change(me, PinChange.Set("1234"), kids = false)
            assertFalse(
                store.pin!!
                    .hash
                    .decodeToString()
                    .contains("1234"),
            )
            assertEquals(PinCheck.Correct, check(me, "1234"))
            assertEquals(PinCheck.Wrong(triesLeft = 4), check(me, "4321"))
        }

    @Test
    fun wrongTriesLeadToWaitsThatGrow() =
        runTest {
            change(me, PinChange.Set("1234"), kids = false)
            repeat(4) { assertEquals(PinCheck.Wrong(4 - it), check(me, "0000")) }
            assertEquals(PinCheck.Blocked(now + 30_000), check(me, "0000"))
            // Even the right PIN waits.
            assertEquals(PinCheck.Blocked(now + 30_000), check(me, "1234"))
            assertEquals(now + 30_000, check.blockedUntil(me))
            now += 30_000
            assertNull(check.blockedUntil(me))
            assertEquals(PinCheck.Blocked(now + 60_000), check(me, "0000"))
            now += 60_000
            assertEquals(PinCheck.Correct, check(me, "1234"))
            assertEquals(PinTries(), store.tries)
        }

    @Test
    fun waitsStopGrowingAtAnHour() {
        assertEquals(0, CheckPin.waitAfter(4))
        assertEquals(30_000, CheckPin.waitAfter(5))
        assertEquals(60 * 60_000L, CheckPin.waitAfter(9))
        assertEquals(60 * 60_000L, CheckPin.waitAfter(50))
    }

    @Test
    fun aClockSetBackDoesNotMakeTheWaitLonger() =
        runTest {
            store.pin = HashedPin(Reversing.hash("1234", byteArrayOf(7)), byteArrayOf(7))
            store.tries = PinTries(9, blockedUntilMillis = now + 1_000 * 60 * 60_000L)
            assertEquals(now + 60 * 60_000L, check.blockedUntil(me))
        }

    @Test
    fun aKidsProfileCannotLoseItsPin() =
        runTest {
            assertFailsWith<IllegalArgumentException> { change(me, PinChange.Keep, kids = true) }
            change(me, PinChange.Set("1234"), kids = true)
            change(me, PinChange.Keep, kids = true)
            assertTrue(store.kids)
            assertFailsWith<IllegalArgumentException> { change(me, PinChange.Remove, kids = true) }
            change(me, PinChange.Remove, kids = false)
            assertNull(store.pin)
        }

    @Test
    fun aPinIsFourDigits() =
        runTest {
            listOf("123", "12345", "12a4", "").forEach {
                assertFailsWith<IllegalArgumentException> { change(me, PinChange.Set(it), kids = false) }
            }
        }

    private class Vault(
        val accounts: Map<SourceId, ProviderAccount>,
    ) : AccountVault {
        override suspend fun load(source: SourceId) = accounts[source]

        override suspend fun save(
            source: SourceId,
            account: ProviderAccount,
        ) = Unit

        override suspend fun remove(source: SourceId) = Unit
    }

    @Test
    fun theProviderPasswordUnlocksAndForgetsTheWrongTries() =
        runTest {
            val vault =
                Vault(
                    mapOf(
                        SourceId(1) to ProviderAccount.M3u("http://example.com/list.m3u"),
                        SourceId(2) to ProviderAccount.Xtream("http://example.com", "user", "secret"),
                    ),
                )
            val recover = RecoverPin(vault, store)
            val profile = kids.copy(sources = setOf(SourceId(1), SourceId(2)))
            store.tries = PinTries(7, now + 60_000)
            assertTrue(recover.isPossible(profile))
            assertFalse(recover(profile, "wrong"))
            assertEquals(7, store.tries.failures)
            assertTrue(recover(profile, "secret"))
            assertEquals(PinTries(), store.tries)
        }

    @Test
    fun playlistsAndPortalsHaveNoPasswordToRecoverWith() =
        runTest {
            val vault =
                Vault(
                    mapOf(
                        SourceId(1) to ProviderAccount.M3u("http://example.com/list.m3u"),
                        SourceId(2) to ProviderAccount.Portal("http://example.com", "00:1A:79:00:00:00"),
                    ),
                )
            val recover = RecoverPin(vault, store)
            val profile = kids.copy(sources = setOf(SourceId(1), SourceId(2)))
            assertFalse(recover.isPossible(profile))
            assertFalse(recover(profile, ""))
        }
}
