package app.zapitch.tv

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.zapitch.domain.model.PictureFit
import app.zapitch.domain.model.PlaybackSettings
import app.zapitch.tv.platform.playbackSettings
import app.zapitch.tv.player.VideoOptions
import app.zapitch.tv.player.VideoSurface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(UnstableApi::class)
@RunWith(AndroidJUnit4::class)
class PictureTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theVideoFollowsTheSettingAsItChanges() {
        var picture by mutableStateOf(PictureFit.Whole)
        compose.setContent { VideoSurface(null, VideoOptions(picture)) }
        compose.waitForIdle()
        assertEquals(AspectRatioFrameLayout.RESIZE_MODE_FIT, playerView().resizeMode)
        picture = PictureFit.Fill
        compose.waitForIdle()
        assertEquals(AspectRatioFrameLayout.RESIZE_MODE_ZOOM, playerView().resizeMode)
        picture = PictureFit.Stretch
        compose.waitForIdle()
        assertEquals(AspectRatioFrameLayout.RESIZE_MODE_FILL, playerView().resizeMode)
    }

    @Test
    fun fourThreeShowsThatShapeInTheMiddleAndTheOthersUseTheWholeScreen() {
        var picture by mutableStateOf(PictureFit.FourThree)
        compose.setContent { VideoSurface(null, VideoOptions(picture)) }
        compose.waitForIdle()
        val view = playerView()
        val screen = compose.activity.window.decorView
        assertEquals(AspectRatioFrameLayout.RESIZE_MODE_FILL, view.resizeMode)
        assertEquals(4f / 3f, view.width.toFloat() / view.height, 0.01f)
        val left = IntArray(2).also(view::getLocationInWindow)[0]
        assertEquals(screen.width - view.width - left, left)
        picture = PictureFit.Whole
        compose.waitForIdle()
        // The same view, so changing it never interrupts what plays.
        assertSame(view, playerView())
        assertEquals(screen.width, view.width)
    }

    @Test
    fun theSettingIsKept() {
        val context = compose.activity
        context.playbackSettings().update(PlaybackSettings(picture = PictureFit.Stretch))
        assertEquals(
            PictureFit.Stretch,
            context
                .playbackSettings()
                .settings.value.picture,
        )
        context.playbackSettings().update(PlaybackSettings())
    }

    private fun playerView(): PlayerView = find(compose.activity.window.decorView)!!

    private fun find(view: View): PlayerView? =
        view as? PlayerView ?: (view as? ViewGroup)?.let { group ->
            (0 until group.childCount).firstNotNullOfOrNull { find(group.getChildAt(it)) }
        }
}
