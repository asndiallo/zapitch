package app.zapitch.core

import app.zapitch.domain.model.DeviceId
import app.zapitch.domain.model.DeviceKey
import app.zapitch.domain.model.PairedDevice
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PairedDevicesTest {
    private val secret = MemorySecret()

    /** As the app finds them when it opens. */
    private fun devices() = StoredPairedDevices(secret)

    private fun device(
        id: String,
        name: String = id,
        key: String = "k3y",
    ) = PairedDevice(DeviceId(id), name, DeviceKey(key))

    @Test
    fun theyAreStillThereWhenTheAppOpensAgain() =
        runTest {
            val first = devices()
            val me = first.me()
            assertEquals(null, secret.text, "nothing to keep yet")
            first.save(device("mac"))
            devices().save(device("tablet"))
            assertEquals(me, devices().me())
            assertEquals(listOf(device("mac"), device("tablet")), devices().devices().first())
        }

    @Test
    fun pairingAgainReplacesTheKey() =
        runTest {
            val devices = devices()
            devices.save(device("mac"))
            devices.save(device("mac", name = "Office", key = "new"))
            assertEquals(listOf(device("mac", "Office", "new")), devices.devices().first())
            devices.remove(DeviceId("mac"))
            assertEquals(emptyList(), devices.devices().first())
        }

    @Test
    fun whatCannotBeReadIsADeviceOfItsOwn() =
        runTest {
            devices().save(device("mac"))
            val me = devices().me()
            secret.text = "{"
            assertNotEquals(me, devices().me())
            assertEquals(emptyList(), devices().devices().first())
        }

    @Test
    fun noKeyShowsInWhatIsLogged() = assertTrue("k3y" !in device("mac").toString())
}
