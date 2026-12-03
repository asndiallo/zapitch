package app.zapitch.tv.platform

import android.content.Context
import androidx.core.content.edit
import app.zapitch.domain.port.UpdatePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PreferencesUpdates(
    context: Context,
) : UpdatePreferences {
    private val preferences = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val _automatic = MutableStateFlow(preferences.getBoolean(AUTOMATIC, true))
    override val automatic: StateFlow<Boolean> = _automatic.asStateFlow()

    override fun setAutomatic(on: Boolean) {
        preferences.edit { putBoolean(AUTOMATIC, on) }
        _automatic.value = on
    }

    override fun lastCheckMillis(): Long = preferences.getLong(LAST_CHECK, 0L)

    override fun checked(atMillis: Long) = preferences.edit { putLong(LAST_CHECK, atMillis) }

    private companion object {
        const val AUTOMATIC = "automatic"
        const val LAST_CHECK = "last-check"
    }
}
