package app.zapitch.tv.ui.live

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.zapitch.domain.catalog.GroupPrefix
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.Station
import app.zapitch.presentation.browse.StationDetails
import app.zapitch.tv.R
import app.zapitch.tv.player.ondemand.ProgressLine
import app.zapitch.tv.ui.component.HintedAction
import app.zapitch.tv.ui.component.Logo
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.clockTime
import app.zapitch.tv.ui.component.minuteClock
import app.zapitch.tv.ui.component.qualitySummary
import kotlin.time.Duration

/** The channel that plays on while someone browses. */
class LiveCorner(
    val station: Station,
    val onExpand: () -> Unit,
    val onStop: () -> Unit,
    /** How long it plays on without a press. */
    val idle: Duration,
    val picture: @Composable () -> Unit,
)

/** Beside the channels: the one that plays on, if any, and what's on the one in focus. */
@Composable
internal fun LiveAside(
    corner: LiveCorner?,
    details: StationDetails?,
    /** The country the screen already shows. */
    group: String?,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
    corner?.let { Playing(it, group, onStop) }
    // Under the picture there is room for less.
    details?.let { Details(it, group, lines = if (corner == null) 5 else 2) }
}

@Composable
private fun Playing(
    corner: LiveCorner,
    group: String?,
    onStop: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val name = GroupPrefix.remove(corner.station.name, group)
    val label = stringResource(R.string.full_screen, name)
    var hint by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            onClick = corner.onExpand,
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).semantics { contentDescription = label },
            shape = ClickableSurfaceDefaults.shape(MaterialTheme.shapes.medium),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
            border =
                ClickableSurfaceDefaults.border(
                    focusedBorder =
                        Border(
                            BorderStroke(3.dp, scheme.inverseSurface),
                            shape = MaterialTheme.shapes.medium,
                        ),
                ),
        ) {
            Box(Modifier.fillMaxSize().background(Color.Black)) { corner.picture() }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Logo(corner.station.preferred.logoUrl, 28.dp)
            OneLine(hint ?: name, MaterialTheme.typography.titleSmall, Modifier.weight(1f))
            HintedAction(R.drawable.ic_close, stringResource(R.string.stop), onStop, onHint = { hint = it })
        }
    }
}

@Composable
private fun Details(
    details: StationDetails,
    group: String?,
    lines: Int,
) {
    val station = details.station
    val now = details.guide.now
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Logo(station.preferred.logoUrl, 28.dp)
            SoftText(
                listOfNotNull(GroupPrefix.remove(station.name, group), qualitySummary(station)).joinToString("   "),
            )
        }
        if (now == null) {
            SoftText(stringResource(R.string.no_information))
        } else {
            Now(now, lines)
        }
        listOfNotNull(details.guide.next, details.guide.later).forEach {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                SoftText(clockTime(it.startMillis))
                OneLine(it.title, MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun Now(
    programme: Programme,
    lines: Int,
) {
    Text(
        programme.title,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.titleLarge,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        SoftText("${clockTime(programme.startMillis)} – ${clockTime(programme.endMillis)}")
        ProgressLine(
            programme.fraction(minuteClock()),
            Modifier.width(80.dp),
            color = MaterialTheme.colorScheme.primary,
        )
    }
    programme.description?.takeIf { it.isNotBlank() }?.let {
        Text(it, maxLines = lines, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun OneLine(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
) = Text(text, modifier, maxLines = 1, overflow = TextOverflow.Ellipsis, style = style)
