package app.zapitch.tv.ui.ondemand

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleKey
import app.zapitch.presentation.ondemand.TitleLook
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.IconAction
import app.zapitch.tv.ui.component.ScreenFocus
import app.zapitch.tv.ui.featured.CardRow
import app.zapitch.tv.ui.featured.FeaturedPlace
import app.zapitch.tv.ui.shell.rememberFocus
import app.zapitch.tv.ui.theme.ScreenFrame
import app.zapitch.tv.ui.theme.screenEdge

/** After a movie or a show's last episode, what to go on with. Nothing here starts by itself. */
@Composable
fun WatchNextScreen(
    titles: List<Title>,
    look: TitleLook?,
    onLook: (TitleKey?) -> Unit,
    onOpen: (Title) -> Unit,
    onClose: () -> Unit,
) = ScreenFrame {
    ScreenFocus { first ->
        Box(Modifier.fillMaxSize().focusRequester(first)) {
            FeaturedPlace(
                rows =
                    listOf(
                        CardRow("next", stringResource(R.string.watch_next), titles.map { titleCard(it, onOpen) }),
                    ),
                look = look,
                onLook = { key, _ -> onLook(key) },
                controls = {
                    IconAction(
                        R.drawable.ic_close,
                        stringResource(R.string.close),
                        onClose,
                        Modifier.rememberFocus("close"),
                    )
                },
                margin = screenEdge,
            )
        }
    }
}
