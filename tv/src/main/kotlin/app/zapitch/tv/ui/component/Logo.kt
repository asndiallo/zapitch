package app.zapitch.tv.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import coil3.compose.AsyncImage

/**
 * On a dark tile, so light logos stay visible when the card is focused and white. Takes no space when there's none or
 * it can't be loaded.
 */
@Composable
internal fun Logo(
    url: String?,
    size: Dp = 40.dp,
) {
    var failed by remember(url) { mutableStateOf(false) }
    if (url == null || failed) return
    AsyncImage(
        model = url,
        contentDescription = null,
        modifier =
            Modifier
                .size(size)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.background)
                .padding(4.dp),
        onError = { failed = true },
    )
}
