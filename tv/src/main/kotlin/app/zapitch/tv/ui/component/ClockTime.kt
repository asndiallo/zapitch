package app.zapitch.tv.ui.component

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import app.zapitch.domain.model.Programme
import java.util.Date

/** In the TV's own time zone and clock style. */
@Composable
internal fun clockTime(epochMillis: Long): String =
    DateFormat.getTimeFormat(LocalContext.current).format(Date(epochMillis))

@Composable
internal fun timeRange(programme: Programme): String =
    "${clockTime(programme.startMillis)} – ${clockTime(programme.endMillis)}"
