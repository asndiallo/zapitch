package app.zapitch.tv.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.domain.model.ProfileColor

@Composable
internal fun ProfileBadge(
    name: String,
    color: ProfileColor,
    size: Dp = 32.dp,
) {
    Box(Modifier.size(size).background(color.value, CircleShape), contentAlignment = Alignment.Center) {
        Text(
            name.trim().take(1).uppercase(),
            color = Color.Black,
            style = if (size > 48.dp) MaterialTheme.typography.displaySmall else MaterialTheme.typography.titleSmall,
        )
    }
}

private val ProfileColor.value: Color
    get() =
        when (this) {
            ProfileColor.Lime -> Color(0xFFC6F24E)
            ProfileColor.Sky -> Color(0xFF7CC7FF)
            ProfileColor.Coral -> Color(0xFFFF9B85)
            ProfileColor.Violet -> Color(0xFFC9A7FF)
            ProfileColor.Amber -> Color(0xFFFFCB57)
            ProfileColor.Teal -> Color(0xFF5FE0C8)
        }
