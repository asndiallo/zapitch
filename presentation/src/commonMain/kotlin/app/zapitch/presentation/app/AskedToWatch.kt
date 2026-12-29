package app.zapitch.presentation.app

import app.zapitch.domain.model.HomeScreenLink
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What was chosen on the device's home screen, until it opens. */
public class AskedToWatch {
    private val _link = MutableStateFlow<HomeScreenLink?>(null)
    public val link: StateFlow<HomeScreenLink?> = _link.asStateFlow()

    public fun ask(link: HomeScreenLink) {
        _link.value = link
    }

    public fun done() {
        _link.value = null
    }
}
