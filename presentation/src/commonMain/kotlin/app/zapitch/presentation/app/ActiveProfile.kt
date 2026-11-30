package app.zapitch.presentation.app

import app.zapitch.domain.model.ProfileId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Who is watching. Kept only while the app runs, so a shared TV asks again next time. */
public class ActiveProfile {
    private val _id = MutableStateFlow<ProfileId?>(null)
    public val id: StateFlow<ProfileId?> = _id.asStateFlow()

    public fun select(profile: ProfileId) {
        _id.value = profile
    }

    public fun leave() {
        _id.value = null
    }
}
