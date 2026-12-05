package app.zapitch.tv.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.zapitch.presentation.player.StreamRequest
import app.zapitch.presentation.player.StreamStep

/**
 * Plays in [player] the stream the screen asks for. A link that a player before it opened, before the app was left,
 * isn't opened again: [onReload] asks for a new one, as [StreamStep] says.
 */
@Composable
internal fun <P : Any> PlayStream(
    player: P?,
    stream: StreamRequest?,
    onReload: () -> Unit,
    stop: P.() -> Unit,
    open: P.(StreamRequest) -> Unit,
) {
    val reload by rememberUpdatedState(onReload)
    val stopping by rememberUpdatedState(stop)
    val opening by rememberUpdatedState(open)
    // Kept if the activity is made again, which also makes a new player.
    var lastOpened by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(player, stream) {
        val playing = player ?: return@LaunchedEffect
        when (StreamStep.of(stream, lastOpened)) {
            StreamStep.Stop -> {
                playing.stopping()
            }

            StreamStep.AskAgain -> {
                reload()
            }

            StreamStep.Open -> {
                if (stream != null) {
                    lastOpened = stream.number
                    playing.opening(stream)
                }
            }
        }
    }
}
