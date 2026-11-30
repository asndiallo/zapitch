package app.zapitch.domain.catalog

/** Channel lists and guides often disagree about capitals. */
public object GuideIds {
    public fun normalize(id: String?): String? = id?.trim()?.lowercase()?.ifEmpty { null }
}
