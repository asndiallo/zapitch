package app.zapitch.tv.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text

@Composable
fun PlaceTitle(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium)
}

/** The name of a row or of a part of a screen. */
@Composable
fun SectionTitle(text: String) {
    Text(text, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
}

@Composable
fun SoftText(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
