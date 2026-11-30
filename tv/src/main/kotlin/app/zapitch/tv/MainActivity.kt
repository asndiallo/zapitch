package app.zapitch.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import app.zapitch.tv.navigation.ZapitchNavigation
import app.zapitch.tv.ui.component.isolateFromKeyboard
import app.zapitch.tv.ui.theme.ZapitchTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.isolateFromKeyboard()
        val container = (application as ZapitchApp).container
        setContent {
            ZapitchTheme { ZapitchNavigation(container) }
        }
    }
}
