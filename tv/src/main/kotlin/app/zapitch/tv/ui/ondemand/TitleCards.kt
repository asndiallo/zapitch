package app.zapitch.tv.ui.ondemand

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.zapitch.domain.model.Title
import app.zapitch.tv.R
import app.zapitch.tv.ui.featured.Featured
import app.zapitch.tv.ui.featured.RowCard

/** A poster in a row, with more about it above the rows. */
internal fun titleCard(
    title: Title,
    onTitle: (Title) -> Unit,
) = RowCard(title.key.focusId, Featured(title.name, summary(title)), title.key) {
    Box(Modifier.width(posterWidth)) {
        PosterCard(title.name, title.posterUrl, summary(title), onClick = { onTitle(title) }, modifier = it)
    }
}

/** Ends the row of a category that has more, named [name]. */
internal fun seeAllCard(
    name: String,
    about: String,
    onClick: () -> Unit,
) = RowCard("all", Featured(name, facts = "", text = about)) { SeeAll(onClick, it) }

/** As large as a poster. */
@Composable
private fun SeeAll(
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.width(posterWidth).aspectRatio(POSTER_RATIO),
        shape = ClickableSurfaceDefaults.shape(MaterialTheme.shapes.medium),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = scheme.surfaceVariant,
                contentColor = scheme.onSurface,
                focusedContainerColor = scheme.inverseSurface,
                focusedContentColor = scheme.inverseOnSurface,
            ),
    ) {
        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(painterResource(R.drawable.ic_grid_view), contentDescription = null, Modifier.size(28.dp))
            Text(stringResource(R.string.see_all), style = MaterialTheme.typography.titleSmall)
        }
    }
}
