package app.zapitch.domain.model

/** Titles worth a look because of one that was watched. */
public data class Suggestion(
    val because: TitleKey,
    val name: String,
    val titles: List<Title>,
)
