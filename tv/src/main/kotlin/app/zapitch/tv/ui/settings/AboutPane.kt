package app.zapitch.tv.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.tv.R
import app.zapitch.tv.platform.AppVersion
import app.zapitch.tv.ui.component.SoftText

@Composable
fun AboutPane(version: AppVersion) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.version, version.name, version.build),
            style = MaterialTheme.typography.titleMedium,
        )
        SoftText(stringResource(R.string.about_privacy))
        SoftText(stringResource(R.string.about_license))
    }
}
