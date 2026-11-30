package app.zapitch.domain.catalog

public object GroupPrefix {
    private val separators = charArrayOf('|', '┃', ':')

    /** "US| NEWS" without "US", for places that already say which country it is. */
    public fun remove(
        name: String,
        group: String?,
    ): String {
        val bare = name.trimStart(*separators).trimStart()
        if (group.isNullOrEmpty() || !bare.startsWith(group, ignoreCase = true)) return name
        val rest = bare.drop(group.length).trimStart()
        val shortened = if (rest.isNotEmpty() && rest.first() in separators) rest.trimStart(*separators).trim() else ""
        return shortened.ifEmpty { name }
    }
}
