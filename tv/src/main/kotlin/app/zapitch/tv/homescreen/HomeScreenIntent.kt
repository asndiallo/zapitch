package app.zapitch.tv.homescreen

import android.content.Context
import android.content.Intent
import app.zapitch.domain.model.HomeScreenLink
import app.zapitch.domain.model.PlayableKey
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.tv.MainActivity

/** Opens Zapitch at a title from outside. It names the title by the app's own numbers, never by an address. */
internal object HomeScreenIntent {
    private const val ACTION = "app.zapitch.tv.action.GO_ON_WITH"
    private const val LINK = "link"
    private const val PARTS = 5
    private const val MOVIE = "-"

    fun of(
        context: Context,
        link: HomeScreenLink,
    ): Intent =
        Intent(ACTION)
            .setClass(context, MainActivity::class.java)
            .putExtra(LINK, write(link))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun read(intent: Intent): HomeScreenLink? =
        intent.takeIf { it.action == ACTION }?.getStringExtra(LINK)?.let(::parse)

    fun write(link: HomeScreenLink): String {
        val (source, kind, id) = link.playable.title
        return listOf(link.profile.value, source.value, kind.name, id, link.playable.episode ?: MOVIE).joinToString("/")
    }

    /** Any app can send one, so anything else is null. */
    fun parse(text: String): HomeScreenLink? {
        val parts = text.split('/')
        if (parts.size != PARTS) return null
        val kind = TitleKind.entries.firstOrNull { it.name == parts[2] } ?: return null
        val episode = if (parts[4] == MOVIE) null else parts[4].toLongOrNull() ?: return null
        val title =
            TitleKey(
                SourceId(parts[1].toLongOrNull() ?: return null),
                kind,
                parts[3].toLongOrNull() ?: return null,
            )
        return HomeScreenLink(ProfileId(parts[0].toLongOrNull() ?: return null), PlayableKey(title, episode))
    }
}
