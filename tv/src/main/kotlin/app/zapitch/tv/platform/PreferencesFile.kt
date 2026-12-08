package app.zapitch.tv.platform

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import app.zapitch.core.SettingsFile
import app.zapitch.core.StoredPlaybackSettings
import app.zapitch.domain.port.PlaybackSettingsStore

/** Settings kept in Android's own preferences. */
class PreferencesFile(
    private val preferences: SharedPreferences,
) : SettingsFile {
    override fun string(key: String): String? = preferences.getString(key, null)

    override fun boolean(key: String): Boolean? =
        if (preferences.contains(key)) preferences.getBoolean(key, false) else null

    override fun write(
        strings: Map<String, String>,
        booleans: Map<String, Boolean>,
    ) {
        preferences.edit {
            strings.forEach { (key, value) -> putString(key, value) }
            booleans.forEach { (key, value) -> putBoolean(key, value) }
        }
    }
}

/** The playback settings, where every version of the app has kept them. */
fun Context.playbackSettings(): PlaybackSettingsStore =
    StoredPlaybackSettings(PreferencesFile(getSharedPreferences("playback", Context.MODE_PRIVATE)))
