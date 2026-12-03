package app.zapitch.tv.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.presentation.update.UpdateState
import app.zapitch.tv.R
import app.zapitch.tv.platform.AppVersion
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.shell.rememberFocus
import app.zapitch.tv.ui.update.text

/** [update] is null in a build that doesn't take releases. */
@Composable
fun AboutPane(
    version: AppVersion,
    update: UpdateState?,
    onToggleAutomatic: () -> Unit,
    onCheck: () -> Unit,
    onUpdate: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            stringResource(R.string.version, version.name, version.build),
            Modifier.padding(bottom = 10.dp),
            style = MaterialTheme.typography.titleMedium,
        )
        if (update != null) {
            val release = update.release
            if (release == null) {
                TvRow(
                    stringResource(R.string.check_now),
                    onCheck,
                    Modifier.rememberFocus("update"),
                    supporting = update.step.text(),
                )
            } else {
                TvRow(
                    stringResource(R.string.update_to, release.version.toString()),
                    onUpdate,
                    Modifier.rememberFocus("update"),
                    supporting = update.step.text() ?: release.summary,
                )
            }
            TvRow(
                stringResource(R.string.check_for_updates),
                onToggleAutomatic,
                Modifier.rememberFocus("check-for-updates"),
                detail = stringResource(if (update.automatic) R.string.on else R.string.off),
                supporting = stringResource(R.string.check_for_updates_detail),
            )
        }
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SoftText(stringResource(R.string.about_privacy))
            SoftText(stringResource(R.string.about_license))
        }
    }
}
