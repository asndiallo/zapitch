package app.zapitch.tv.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.RenderersFactory

/**
 * Lets FFmpeg decode the sound the TV can't, such as AC-3 or DTS on boxes without a licence for them. The TV's own
 * decoders still come first, so sound it can decode, or pass on to an amplifier, goes the usual way.
 */
@OptIn(UnstableApi::class)
internal fun renderers(context: Context): RenderersFactory =
    DefaultRenderersFactory(context).setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
