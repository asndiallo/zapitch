package app.zapitch.tv

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.zapitch.domain.model.DeviceId
import app.zapitch.tv.platform.LanService
import app.zapitch.tv.platform.NsdAdvertiser
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NsdAdvertiserTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    /** Android forgets an announcement that failed as it does one that was withdrawn, and then refuses to end it. */
    @Test
    fun endingAnAnnouncementAndroidHasForgottenIsHarmless() {
        val advertised = NsdAdvertiser(context, LanService.Sync).advertise("127.0.0.1:40123", DeviceId("me"))
        repeat(4) {
            advertised.close()
            Thread.sleep(500)
        }
    }
}
