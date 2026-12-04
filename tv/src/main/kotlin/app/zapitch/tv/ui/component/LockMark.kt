package app.zapitch.tv.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import app.zapitch.tv.R

/** A small lock on the corner of an icon or badge: choosing it asks for a PIN. */
@Composable
internal fun BoxScope.LockMark(size: Dp = 14.dp) {
    Box(
        Modifier
            .align(Alignment.BottomEnd)
            .offset(x = size / 3, y = size / 3)
            .size(size)
            .background(Color.Black, CircleShape)
            .padding(size / 7),
        contentAlignment = Alignment.Center,
    ) {
        // The row or button it marks already says it's locked.
        Icon(painterResource(R.drawable.ic_lock), contentDescription = null, tint = Color.White)
    }
}
