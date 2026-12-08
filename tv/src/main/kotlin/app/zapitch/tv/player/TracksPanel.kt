package app.zapitch.tv.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import app.zapitch.domain.playback.MediaTrack
import app.zapitch.domain.playback.MediaTracks
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.component.checkedTitle

@Composable
internal fun TracksPanel(
    tracks: MediaTracks,
    onAudio: (MediaTrack) -> Unit,
    onSubtitles: (MediaTrack?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    LazyColumn(
        modifier
            .fillMaxHeight()
            .width(340.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 20.dp, vertical = 27.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (tracks.audio.isNotEmpty()) {
            item("audio") { Heading(R.drawable.ic_audio, R.string.audio) }
            itemsIndexed(tracks.audio) { index, track ->
                val modifier = if (index == 0) Modifier.focusRequester(first) else Modifier
                TvRow(checkedTitle(trackLabel(track), track.selected), { onAudio(track) }, modifier)
            }
        }
        if (tracks.subtitles.isNotEmpty()) {
            item("subtitles") { Heading(R.drawable.ic_subtitles, R.string.subtitles) }
            item("off") {
                val off = tracks.subtitles.none { it.selected }
                val modifier = if (tracks.audio.isEmpty()) Modifier.focusRequester(first) else Modifier
                TvRow(checkedTitle(stringResource(R.string.off), off), { onSubtitles(null) }, modifier)
            }
            itemsIndexed(tracks.subtitles) { _, track ->
                TvRow(checkedTitle(trackLabel(track), track.selected), { onSubtitles(track) })
            }
        }
    }
}

@Composable
private fun Heading(
    icon: Int,
    text: Int,
) {
    Row(
        Modifier.padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = MaterialTheme.colorScheme.onSurfaceVariant
        Icon(painterResource(icon), contentDescription = null, Modifier.size(20.dp), tint)
        SoftText(stringResource(text))
    }
}

@Composable
private fun trackLabel(track: MediaTrack): String {
    val layout = soundLayout(track.channels)?.let { stringResource(it) }
    val parts = listOfNotNull(track.label.ifEmpty { null }, layout).distinct()
    return parts.joinToString(MediaTracks.SEPARATOR).ifEmpty { stringResource(R.string.unnamed_track) }
}

/** The usual names of sound layouts; other counts go unnamed rather than as a bare number. */
internal fun soundLayout(channels: Int?): Int? =
    when (channels) {
        1 -> R.string.sound_mono
        2 -> R.string.sound_stereo
        6 -> R.string.sound_5_1
        8 -> R.string.sound_7_1
        else -> null
    }
