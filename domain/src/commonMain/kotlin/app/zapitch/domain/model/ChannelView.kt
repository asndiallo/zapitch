package app.zapitch.domain.model

/** How a profile sees a category's channels. */
public enum class ChannelView {
    /** Names in a column, quick to scan. */
    List,

    /** Cards with what's on and how far through it is. */
    Tiles,
}
