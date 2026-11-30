package app.zapitch.tv

import android.app.Application
import app.zapitch.tv.di.AppContainer
import app.zapitch.tv.platform.imageLoader
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader

class ZapitchApp :
    Application(),
    SingletonImageLoader.Factory {
    val container by lazy { AppContainer(this) }

    override fun newImageLoader(context: PlatformContext): ImageLoader = imageLoader(context)
}
