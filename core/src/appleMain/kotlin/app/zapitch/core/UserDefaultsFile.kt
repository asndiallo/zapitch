package app.zapitch.core

import platform.Foundation.NSUserDefaults

/** Settings kept in the app's own defaults. */
public class UserDefaultsFile(
    private val defaults: NSUserDefaults = NSUserDefaults.standardUserDefaults,
) : SettingsFile {
    override fun string(key: String): String? = defaults.stringForKey(key)

    override fun boolean(key: String): Boolean? =
        if (defaults.objectForKey(key) !=
            null
        ) {
            defaults.boolForKey(key)
        } else {
            null
        }

    override fun write(
        strings: Map<String, String>,
        booleans: Map<String, Boolean>,
    ) {
        strings.forEach { (key, value) -> defaults.setObject(value, key) }
        booleans.forEach { (key, value) -> defaults.setBool(value, key) }
    }
}
