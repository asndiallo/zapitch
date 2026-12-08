package app.zapitch.core

/** Where a platform keeps small settings by name: SharedPreferences on Android, UserDefaults on Apple platforms. */
public interface SettingsFile {
    public fun string(key: String): String?

    public fun boolean(key: String): Boolean?

    /** Writes all of these together. */
    public fun write(
        strings: Map<String, String>,
        booleans: Map<String, Boolean>,
    )
}
