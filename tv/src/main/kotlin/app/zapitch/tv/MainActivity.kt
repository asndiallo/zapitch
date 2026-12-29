package app.zapitch.tv

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.zapitch.tv.homescreen.HomeScreenIntent
import app.zapitch.tv.navigation.ZapitchNavigation
import app.zapitch.tv.ui.component.isolateFromKeyboard
import app.zapitch.tv.ui.theme.ZapitchTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val container get() = (application as ZapitchApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.isolateFromKeyboard()
        // Made again by the system, it has the same intent, which was answered already.
        if (savedInstanceState == null) answer(intent)
        // Other devices are only answered while Zapitch is on screen.
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { container.syncHost.serve() } }
        setContent {
            ZapitchTheme { ZapitchNavigation(container) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        answer(intent)
    }

    override fun onStop() {
        super.onStop()
        container.showOnHomeScreen()
    }

    private fun answer(intent: Intent) {
        HomeScreenIntent.read(intent)?.let(container.askedToWatch::ask)
    }
}
