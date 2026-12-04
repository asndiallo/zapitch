package app.zapitch.tv.ui.shell

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.zapitch.domain.model.Profile
import app.zapitch.tv.ui.component.LockMark
import app.zapitch.tv.ui.profile.ProfileBadge

internal val sidebarWidth = 76.dp
private val expandedWidth = 220.dp

/** Tucked away while browsing. It opens when focus enters it, always at the current place. */
@Composable
internal fun Sidebar(
    place: Place,
    profile: Profile,
    expanded: Boolean,
    currentFocus: FocusRequester,
    /** Takes focus back when it wasn't the user who moved it here. False when there's nothing to take it. */
    returnFocus: () -> Boolean,
    onFocus: (Boolean) -> Unit,
    onPlace: (Place) -> Unit,
    onProfile: () -> Unit,
) {
    val width by animateDpAsState(if (expanded) expandedWidth else sidebarWidth, label = "sidebar")
    Column(
        Modifier
            .fillMaxHeight()
            .width(width)
            .background(if (expanded) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
            .onFocusChanged { onFocus(it.hasFocus) }
            .focusProperties {
                onEnter = {
                    // Focus also ends up here when the focused item disappears.
                    val byUser = requestedFocusDirection == FocusDirection.Left
                    if (byUser || !returnFocus()) currentFocus.requestFocus()
                }
            }.focusGroup()
            .padding(horizontal = 12.dp, vertical = 27.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // A kids profile asks for its PIN to leave it or open settings, and says so before.
        Item(profile.name, expanded, onProfile) {
            ProfileBadge(profile.name, profile.color, size = 24.dp, locked = profile.kids)
        }
        Places(Place.entries - Place.Settings, place, expanded, currentFocus, onPlace)
        Spacer(Modifier.weight(1f))
        Places(listOf(Place.Settings), place, expanded, currentFocus, onPlace, locked = profile.kids)
    }
}

@Composable
private fun ColumnScope.Places(
    places: List<Place>,
    current: Place,
    expanded: Boolean,
    currentFocus: FocusRequester,
    onPlace: (Place) -> Unit,
    locked: Boolean = false,
) {
    places.forEach { place ->
        Item(
            label = stringResource(place.label),
            expanded = expanded,
            onClick = { onPlace(place) },
            modifier = if (place == current) Modifier.focusRequester(currentFocus) else Modifier,
            selected = place == current,
        ) {
            Box {
                Icon(painterResource(place.icon), contentDescription = null, Modifier.size(22.dp))
                if (locked) LockMark()
            }
        }
    }
}

@Composable
private fun Item(
    label: String,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    icon: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().semantics { contentDescription = label },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = if (selected) scheme.secondaryContainer else Color.Transparent,
                contentColor = scheme.onSurface,
                focusedContainerColor = scheme.inverseSurface,
                focusedContentColor = scheme.inverseOnSurface,
            ),
    ) {
        Row(
            Modifier.heightIn(min = 44.dp).padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { icon() }
            if (expanded) {
                Text(
                    label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
    }
}
